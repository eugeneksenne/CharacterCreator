package com.example.core.character

import kotlinx.serialization.Serializable

@Serializable
data class ClothingColors(
    val primary: String,
    val secondary: String? = null
)

@Serializable
data class ClothStiffness(
    val stretch: Float? = null,
    val bend: Float? = null
)

@Serializable
data class ClothConfig(
    val maxDistance: Float? = null,
    val stiffness: ClothStiffness? = null,
    val bendVertical: Float? = null,
    val wind: Float? = null,
    val thickness: Float? = null,
    val layerThickness: Float? = null,
    val limit: String? = null,
    val limitSlack: Float? = null,
    val limitSlackPinned: Float? = null,
    val damping: Float? = null,
    val gravityScale: Float? = null,
    val friction: Float? = null
)

@Serializable
data class GarmentStyleSpec(
    val cut: String = "default",
    val sleeveLength: Float = 0f,
    val hemLength: Float = 0f,
    val fitEase: Float = 0f,
    val necklineDepth: Float = 0f,
    val hemFlare: Float = 0f,
    val pattern: String = "solid",
    val patternScale: Float = 12f,
    val styleNote: String? = null,
    val cutId: String = "default",
    val treatments: List<String> = emptyList(),
    val thighScale: Float = 0f,
    val kneeScale: Float = 0f,
    val ankleScale: Float = 0f,
    val riseDelta: Float = 0f,
    val stackAmt: Float = 0f,
    val pocketBulge: Float = 0f,
    val pleatAmt: Float = 0f,
    val fitMode: String = "normal",
    val shoeSize: Float = 0f,
    val shoeWidth: String = "standard",
    val shoeSoleVariant: String = "standard"
)

@Serializable
data class ClothingItem(
    val id: String,
    val file: String,
    val slot: String,
    val occupies: List<String>? = null,
    val conflicts: List<String> = emptyList(),
    val layer: Int = 0,
    val hidesBodyZones: List<String> = emptyList(),
    val collidesAsLayer: Boolean? = null,
    val sex: String? = null,
    val label: Map<String, String> = emptyMap(),
    val colors: ClothingColors,
    val cloth: ClothConfig? = null,
    val style: GarmentStyleSpec? = null,
    val license: String? = null,
    val source: String? = null
)

@Serializable
data class ClothingCatalog(
    val version: Int = 1,
    val slots: List<String> = emptyList(),
    val slotLabels: Map<String, Map<String, String>> = emptyMap(),
    val default: List<String> = emptyList(),
    val underwearSlots: List<String> = listOf("underwear"),
    val defaultUnderwear: Map<String, List<String>> = emptyMap(),
    val bodyZoneAttribute: String = "_CCZONE",
    val bodyZones: Map<String, Int> = emptyMap(),
    val items: List<ClothingItem> = emptyList()
)

@Serializable
data class HairStyleSpec(
    val lengthScale: Float = 0f,
    val crownLift: Float = 0f,
    val sideTaper: Float = 0f,
    val volumeScale: Float = 0f,
    val waveAmp: Float = 0f,
    val sweptBack: Float = 0f,
    val asymmetry: Float = 0f,
    val mirrorX: Boolean = false,
    val variantId: String = "default",
    val bangs: String = "none",
    val hairlineHeight: Float = 0f,
    val scalpFade: Float = 0f,
    val textureType: Int = 1,
    val shine: Float = 0.65f,
    val flyaways: Float = 0.45f,
    val attachmentMode: String = "none"
) {
    fun requiresGeometryRebuild(): Boolean =
        kotlin.math.abs(lengthScale) >= 1e-4f ||
            kotlin.math.abs(crownLift) >= 1e-4f ||
            kotlin.math.abs(sideTaper) >= 1e-4f ||
            kotlin.math.abs(volumeScale) >= 1e-4f ||
            kotlin.math.abs(waveAmp) >= 1e-4f ||
            kotlin.math.abs(sweptBack) >= 1e-4f ||
            kotlin.math.abs(asymmetry) >= 1e-4f ||
            mirrorX ||
            (bangs.isNotEmpty() && bangs != "none") ||
            kotlin.math.abs(hairlineHeight) >= 1e-4f ||
            textureType > 1 ||
            flyaways > 0.05f ||
            (attachmentMode.isNotEmpty() && attachmentMode != "none")

    fun isNeutral(): Boolean =
        kotlin.math.abs(lengthScale) < 1e-4f &&
            kotlin.math.abs(crownLift) < 1e-4f &&
            kotlin.math.abs(sideTaper) < 1e-4f &&
            kotlin.math.abs(volumeScale) < 1e-4f &&
            kotlin.math.abs(waveAmp) < 1e-4f &&
            kotlin.math.abs(sweptBack) < 1e-4f &&
            kotlin.math.abs(asymmetry) < 1e-4f &&
            !mirrorX &&
            (bangs.isEmpty() || bangs == "none") &&
            kotlin.math.abs(hairlineHeight) < 1e-4f &&
            (attachmentMode.isEmpty() || attachmentMode == "none") &&
            textureType <= 1
}

@Serializable
data class HairVariation(
    val id: String,
    val label: Map<String, String> = emptyMap(),
    val style: HairStyleSpec = HairStyleSpec()
)

@Serializable
data class HairStyle(
    val id: String,
    val file: String,
    val sex: String? = null,
    val category: String? = null,
    val style: HairStyleSpec? = null,
    val variations: List<HairVariation> = emptyList(),
    val label: Map<String, String> = emptyMap(),
    val license: String? = null,
    val source: String? = null
)

@Serializable
data class HairManifest(
    val version: Int = 1,
    val default: String? = null,
    val styles: List<HairStyle> = emptyList()
)

@Serializable
data class ColliderCapsuleJson(
    val name: String = "",
    val from: String,
    val to: String,
    val radius: Float,
    val t0: Float? = null,
    val t1: Float? = null,
    val sphere: Boolean = false,
    val clothLimit: kotlinx.serialization.json.JsonElement? = null,
    val radiusMorphs: Map<String, Float> = emptyMap()
)

@Serializable
data class ClothColliderSetJson(
    val capsules: List<ColliderCapsuleJson> = emptyList()
)

@Serializable
data class BodyCollidersJson(
    val version: Int = 1,
    val capsules: List<ColliderCapsuleJson> = emptyList(),
    val cloth: ClothColliderSetJson? = null
)

@Serializable
data class AssetLicenseEntry(
    val type: String = "",
    val asset: String = "",
    val license: String = "",
    val author: String? = null,
    val source: String? = null
)
