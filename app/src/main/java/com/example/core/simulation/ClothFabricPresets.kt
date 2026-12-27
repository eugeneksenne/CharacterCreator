package com.example.core.simulation

import com.example.core.character.ClothConfig
import kotlinx.serialization.Serializable
import kotlin.math.max

enum class ClothInteractionMode {
    ORBIT,
    GRAB,
    PIN
}

data class ClothFabricMaterial(
    val id: String,
    val labelKey: String,
    val stretch: Float,
    val compress: Float,
    val bend: Float,
    val bendVertical: Float,
    val damping: Float,
    val gravityScale: Float,
    val wind: Float,
    val friction: Float,
    val thickness: Float = 0.009f,
    val pressure: Float = 0f
)

@Serializable
data class GarmentPhysicsSpec(
    val fabricPreset: String = "auto",
    val gravityScale: Float = 1f,
    val stretchStiffness: Float = -1f,
    val bendStiffness: Float = -1f,
    val pressure: Float = 0f,
    val shrinkage: Float = 1f,
    val friction: Float = -1f,
    val windMultiplier: Float = 1f,
    val damping: Float = -1f
) {
    fun isDefault(): Boolean =
        fabricPreset == "auto" &&
            kotlin.math.abs(gravityScale - 1f) < 1e-3f &&
            stretchStiffness < 0f &&
            bendStiffness < 0f &&
            kotlin.math.abs(pressure) < 1e-3f &&
            kotlin.math.abs(shrinkage - 1f) < 1e-3f &&
            friction < 0f &&
            kotlin.math.abs(windMultiplier - 1f) < 1e-3f &&
            damping < 0f
}

object ClothFabricPresets {
    val PRESET_IDS = listOf(
        "auto",
        "silk_chiffon",
        "satin",
        "cotton_jersey",
        "linen",
        "denim",
        "wool_coat",
        "leather"
    )

    val MATERIALS: Map<String, ClothFabricMaterial> = mapOf(
        "silk_chiffon" to ClothFabricMaterial(
            id = "silk_chiffon",
            labelKey = "fab_silk_chiffon",
            stretch = 0.90f,
            compress = 0.25f,
            bend = 0.08f,
            bendVertical = 0.16f,
            damping = 0.06f,
            gravityScale = 0.72f,
            wind = 0.85f,
            friction = 0.12f,
            thickness = 0.007f
        ),
        "satin" to ClothFabricMaterial(
            id = "satin",
            labelKey = "fab_satin",
            stretch = 0.94f,
            compress = 0.35f,
            bend = 0.16f,
            bendVertical = 0.28f,
            damping = 0.08f,
            gravityScale = 0.90f,
            wind = 0.62f,
            friction = 0.16f,
            thickness = 0.008f
        ),
        "cotton_jersey" to ClothFabricMaterial(
            id = "cotton_jersey",
            labelKey = "fab_cotton_jersey",
            stretch = 0.88f,
            compress = 0.48f,
            bend = 0.28f,
            bendVertical = 0.45f,
            damping = 0.12f,
            gravityScale = 1.00f,
            wind = 0.40f,
            friction = 0.34f,
            thickness = 0.008f
        ),
        "linen" to ClothFabricMaterial(
            id = "linen",
            labelKey = "fab_linen",
            stretch = 0.96f,
            compress = 0.56f,
            bend = 0.42f,
            bendVertical = 0.58f,
            damping = 0.13f,
            gravityScale = 0.96f,
            wind = 0.50f,
            friction = 0.38f,
            thickness = 0.009f
        ),
        "denim" to ClothFabricMaterial(
            id = "denim",
            labelKey = "fab_denim",
            stretch = 0.99f,
            compress = 0.72f,
            bend = 0.68f,
            bendVertical = 0.78f,
            damping = 0.16f,
            gravityScale = 1.24f,
            wind = 0.20f,
            friction = 0.54f,
            thickness = 0.010f
        ),
        "wool_coat" to ClothFabricMaterial(
            id = "wool_coat",
            labelKey = "fab_wool_coat",
            stretch = 0.96f,
            compress = 0.68f,
            bend = 0.60f,
            bendVertical = 0.74f,
            damping = 0.17f,
            gravityScale = 1.35f,
            wind = 0.26f,
            friction = 0.48f,
            thickness = 0.012f
        ),
        "leather" to ClothFabricMaterial(
            id = "leather",
            labelKey = "fab_leather",
            stretch = 0.995f,
            compress = 0.82f,
            bend = 0.84f,
            bendVertical = 0.88f,
            damping = 0.22f,
            gravityScale = 1.42f,
            wind = 0.14f,
            friction = 0.58f,
            thickness = 0.012f
        )
    )

    fun defaultPresetFor(clothingId: String?, slot: String?): String {
        val id = clothingId.orEmpty()
        return when {
            id in setOf("jeans", "denim_jacket") -> "denim"
            id in setOf("sundress", "wrap_dress", "sarong_skirt") -> "silk_chiffon"
            id in setOf("cocktail_dress", "dress", "colorblock_midi", "pleated_midi", "satin_slip_dress", "satin_camisole") -> "satin"
            id in setOf("skirt", "mini_skirt") -> "linen"
            id in setOf("hoodie", "cropped_hoodie", "colorblock_hoodie", "crew_sweater", "camel_overcoat", "trenchcoat", "duster_coat", "evening_blazer") -> "wool_coat"
            id in setOf("jacket", "cropped_jacket", "bomber_jacket", "leather_trousers") -> "leather"
            id in setOf("shirt", "striped_oxford", "slim_chinos", "tailored_trousers", "cargo_pants", "linen_camp_shirt", "board_shorts") -> "linen"
            slot == "outerwear" -> "wool_coat"
            slot == "bottom" -> "denim"
            else -> "cotton_jersey"
        }
    }

    fun effectiveMaterial(
        clothingId: String?,
        slot: String?,
        spec: GarmentPhysicsSpec?
    ): ClothFabricMaterial {
        val key = if (spec != null && spec.fabricPreset != "auto" && spec.fabricPreset in MATERIALS) {
            spec.fabricPreset
        } else {
            defaultPresetFor(clothingId, slot)
        }
        return MATERIALS[key] ?: MATERIALS.getValue("cotton_jersey")
    }

    fun resolveParams(
        clothingId: String?,
        slot: String?,
        baseConfig: ClothConfig?,
        overrides: GarmentPhysicsSpec?,
        isTightFit: Boolean = false
    ): ClothParams {
        val mat = effectiveMaterial(clothingId, slot, overrides)
        val hasExplicitMaterial = overrides != null && overrides.fabricPreset != "auto"

        val base = if (baseConfig != null && !hasExplicitMaterial) {
            ClothSolver.clothParams(baseConfig)
        } else {
            val idLower = clothingId.orEmpty().lowercase()
            val isOpenSkirt = idLower == "skirt" || idLower.contains("skirt") || idLower == "pleated_midi"
            val baseLimit = baseConfig?.limit ?: when (slot) {
                "bottom", "underwear" -> "arms,hips,thighs"
                else -> "arms,hips"
            }
            val isUnderwear = slot == "underwear" || slot == "bra"
            val baseSlack = baseConfig?.limitSlack ?: when {
                isUnderwear -> 0.008f
                slot == "bottom" -> if (isOpenSkirt) 0.016f else 0.010f
                slot == "outerwear" -> 0.022f
                else -> 0.015f
            }
            val baseSlackPin = baseConfig?.limitSlackPinned ?: when {
                isUnderwear -> 0.004f
                else -> 0.006f
            }
            val baseMaxDist = baseConfig?.maxDistance ?: when {
                isUnderwear -> 0.038f
                slot == "bottom" -> if (isOpenSkirt) 0.24f else 0.10f
                slot == "outerwear" -> 0.32f
                else -> 0.24f
            }
            val baseThick = baseConfig?.thickness ?: when {
                isUnderwear -> 0.003f
                else -> mat.thickness
            }
            val baseLayerThick = baseConfig?.layerThickness ?: when {
                isUnderwear -> 0.003f
                slot == "bottom" -> if (isOpenSkirt) 0.011f else 0.009f
                slot == "outerwear" -> 0.012f
                else -> 0.009f
            }
            ClothParams(
                stretch = if (isUnderwear) max(mat.stretch, 0.94f) else mat.stretch,
                compress = mat.compress,
                bend = mat.bend,
                bendVertical = mat.bendVertical,
                damping = if (isUnderwear) max(mat.damping, 0.24f) else mat.damping,
                gravityScale = if (isUnderwear) 0.04f else mat.gravityScale,
                wind = if (isUnderwear) 0f else mat.wind,
                friction = mat.friction,
                thickness = baseThick,
                layerThickness = baseLayerThick,
                maxDistance = baseMaxDist,
                limit = baseLimit,
                limitSlack = baseSlack,
                limitSlackPinned = baseSlackPin
            )
        }

        val tuned = if (overrides == null) base else {
            val gScale = (base.gravityScale * overrides.gravityScale).coerceIn(0f, 3.0f)
            val stretch = if (overrides.stretchStiffness >= 0f) overrides.stretchStiffness.coerceIn(0.15f, 1.0f) else base.stretch
            val bend = if (overrides.bendStiffness >= 0f) overrides.bendStiffness.coerceIn(0.02f, 0.96f) else base.bend
            val bendV = if (overrides.bendStiffness >= 0f) (overrides.bendStiffness * 1.15f).coerceIn(0.04f, 0.98f) else base.bendVertical
            val damp = if (overrides.damping >= 0f) overrides.damping.coerceIn(0.02f, 0.50f) else base.damping
            val fric = if (overrides.friction >= 0f) overrides.friction.coerceIn(0f, 0.95f) else base.friction
            val wind = (base.wind * overrides.windMultiplier).coerceIn(0f, 2.5f)
            val pressure = overrides.pressure.coerceIn(-0.6f, 1.8f)
            val restScale = overrides.shrinkage.coerceIn(0.86f, 1.18f)

            base.copy(
                stretch = stretch,
                bend = bend,
                bendVertical = bendV,
                damping = damp,
                gravityScale = gScale,
                wind = wind,
                friction = fric,
                pressure = pressure,
                restScale = restScale
            )
        }

        if (!isTightFit) return tuned
        // Body-hugging garments carry fabric tension: keep minimal clearance, tight leash,
        // low wind response, and strong damping so they never puff or sag off body contours.
        return tuned.copy(
            stretch = max(tuned.stretch, 0.96f),
            damping = max(tuned.damping, 0.28f),
            gravityScale = tuned.gravityScale * 0.18f,
            wind = tuned.wind * 0.12f,
            friction = max(tuned.friction, 0.45f),
            thickness = minOf(tuned.thickness, 0.004f),
            layerThickness = minOf(tuned.layerThickness, 0.0028f),
            maxDistance = tuned.maxDistance?.let { minOf(it, 0.016f) } ?: 0.016f,
            limitSlack = minOf(tuned.limitSlack, 0.0020f),
            limitSlackPinned = tuned.limitSlackPinned?.let { minOf(it, 0.0016f) } ?: 0.0016f
        )
    }
}
