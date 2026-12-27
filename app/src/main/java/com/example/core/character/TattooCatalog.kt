package com.example.core.character

import kotlinx.serialization.Serializable

@Serializable
enum class TattooZone(
    val id: String,
    val bitIndex: Int,
    val labelKey: String,
    val cameraPreset: String
) {
    LEFT_ARM_SLEEVE("left_arm", 0, "tat_zone_left_arm", "torsoSide"),
    RIGHT_ARM_SLEEVE("right_arm", 1, "tat_zone_right_arm", "torso"),
    CHEST("chest", 2, "tat_zone_chest", "torso"),
    BACK("back", 3, "tat_zone_back", "back"),
    LEFT_THIGH("left_thigh", 4, "tat_zone_left_thigh", "legs"),
    RIGHT_THIGH("right_thigh", 5, "tat_zone_right_thigh", "legs"),
    FOREARM_L("forearm_l", 6, "tat_zone_forearm_l", "torsoSide"),
    COLLARBONE("collarbone", 7, "tat_zone_collarbone", "torso");

    val bitMask: Int get() = 1 shl bitIndex

    companion object {
        fun fromId(id: String?): TattooZone? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

@Serializable
enum class TattooMotif(
    val id: String,
    val shaderId: Int,
    val labelKey: String
) {
    BOTANICAL("botanical", 0, "tat_motif_botanical"),
    GEOMETRIC("geometric", 1, "tat_motif_geometric"),
    WAVE("wave", 2, "tat_motif_wave"),
    CELESTIAL("celestial", 3, "tat_motif_celestial"),
    TRIBAL("tribal", 4, "tat_motif_tribal"),
    MINIMAL_BAND("minimal_band", 5, "tat_motif_minimal_band");

    companion object {
        fun fromId(id: String?): TattooMotif? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

data class TattooInk(
    val id: String,
    val labelKey: String,
    val hex: String
)

@Serializable
data class TattooSelection(
    val zone: TattooZone,
    val motif: TattooMotif = TattooMotif.BOTANICAL,
    val inkHex: String = TattooCatalog.DEFAULT_INK_HEX,
    val opacity: Float = 0.82f,
    val scale: Float = 1.0f
)

data class TattooShaderState(
    val zoneMask: Int = 0,
    val motifPack: Int = 0,
    val inkHex: String = TattooCatalog.DEFAULT_INK_HEX,
    val opacity: Float = 0.82f,
    val scale: Float = 1.0f
)

object TattooCatalog {
    const val DEFAULT_INK_HEX = "#141A22"

    val INKS: List<TattooInk> = listOf(
        TattooInk("classic_black", "tat_ink_black", "#141A22"),
        TattooInk("soft_charcoal", "tat_ink_charcoal", "#2A2F36"),
        TattooInk("aged_slate", "tat_ink_slate", "#32414E"),
        TattooInk("deep_navy", "tat_ink_navy", "#182946"),
        TattooInk("crimson_accent", "tat_ink_crimson", "#6B1D28")
    )

    fun zoneMaskOf(selections: Collection<TattooSelection>): Int {
        var mask = 0
        for (sel in selections) {
            mask = mask or sel.zone.bitMask
        }
        return mask
    }

    /**
     * Packs each zone's 3-bit motif ID (0..5) into a 24-bit integer so all 8 zones can render
     * distinct layered motifs simultaneously in a single shader uniform.
     */
    fun packMotifs(selections: Collection<TattooSelection>): Int {
        var packed = 0
        for (sel in selections) {
            val shift = sel.zone.bitIndex * 3
            val clearMask = (0x7 shl shift).inv()
            packed = (packed and clearMask) or ((sel.motif.shaderId and 0x7) shl shift)
        }
        return packed
    }

    fun toShaderState(selections: Collection<TattooSelection>): TattooShaderState {
        if (selections.isEmpty()) return TattooShaderState()
        val last = selections.last()
        val avgOpacity = selections.map { it.opacity.coerceIn(0.15f, 1.0f) }.average().toFloat()
        val avgScale = selections.map { it.scale.coerceIn(0.55f, 1.65f) }.average().toFloat()
        return TattooShaderState(
            zoneMask = zoneMaskOf(selections),
            motifPack = packMotifs(selections),
            inkHex = last.inkHex,
            opacity = avgOpacity.coerceIn(0.15f, 1.0f),
            scale = avgScale.coerceIn(0.55f, 1.65f)
        )
    }
}
