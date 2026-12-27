package com.example.core.character

/**
 * Curated one-tap Colour Harmony palettes that re-harmonize all worn outfit pieces
 * coherently across tops, bottoms, outerwear, footwear, and dresses.
 */
data class ColourHarmonyPalette(
    val id: String,
    val label: String,
    val swatches: List<String>,
    val top: ClothingColors,
    val bottom: ClothingColors,
    val outerwear: ClothingColors,
    val shoes: ClothingColors,
    val dress: ClothingColors,
    val accessoryMetal: String
)

object ColourHarmony {
    val PALETTES: List<ColourHarmonyPalette> = listOf(
        ColourHarmonyPalette(
            id = "monochrome",
            label = "Monochrome",
            swatches = listOf("#15171D", "#3B3F4A", "#9CA2AE", "#ECEEF2"),
            top = ClothingColors("#ECEEF2", "#15171D"),
            bottom = ClothingColors("#15171D", "#3B3F4A"),
            outerwear = ClothingColors("#22252E", "#9CA2AE"),
            shoes = ClothingColors("#15171D", "#ECEEF2"),
            dress = ClothingColors("#15171D", "#6F7582"),
            accessoryMetal = "#D4D8E0"
        ),
        ColourHarmonyPalette(
            id = "neutral",
            label = "Neutral",
            swatches = listOf("#F1ECE3", "#C8B8A2", "#7D6F5E", "#2C2824"),
            top = ClothingColors("#F1ECE3", "#7D6F5E"),
            bottom = ClothingColors("#C8B8A2", "#7D6F5E"),
            outerwear = ClothingColors("#5A4F42", "#C8B8A2"),
            shoes = ClothingColors("#2C2824", "#C8B8A2"),
            dress = ClothingColors("#C8B8A2", "#F1ECE3"),
            accessoryMetal = "#D4AF6A"
        ),
        ColourHarmonyPalette(
            id = "earth",
            label = "Earth",
            swatches = listOf("#3E4A3D", "#8A6240", "#D7C5AD", "#231F1B"),
            top = ClothingColors("#D7C5AD", "#8A6240"),
            bottom = ClothingColors("#3E4A3D", "#283027"),
            outerwear = ClothingColors("#8A6240", "#D7C5AD"),
            shoes = ClothingColors("#231F1B", "#8A6240"),
            dress = ClothingColors("#3E4A3D", "#D7C5AD"),
            accessoryMetal = "#D4AF6A"
        ),
        ColourHarmonyPalette(
            id = "contrast",
            label = "Contrast",
            swatches = listOf("#14161D", "#7F2A33", "#F4F5F7", "#4B505C"),
            top = ClothingColors("#F4F5F7", "#14161D"),
            bottom = ClothingColors("#14161D", "#7F2A33"),
            outerwear = ClothingColors("#7F2A33", "#14161D"),
            shoes = ClothingColors("#14161D", "#F4F5F7"),
            dress = ClothingColors("#7F2A33", "#F4F5F7"),
            accessoryMetal = "#D4D8E0"
        ),
        ColourHarmonyPalette(
            id = "coastal",
            label = "Coastal",
            swatches = listOf("#1E2E4A", "#5F84A2", "#EDEBE6", "#B8A58B"),
            top = ClothingColors("#EDEBE6", "#1E2E4A"),
            bottom = ClothingColors("#1E2E4A", "#5F84A2"),
            outerwear = ClothingColors("#5F84A2", "#EDEBE6"),
            shoes = ClothingColors("#B8A58B", "#EDEBE6"),
            dress = ClothingColors("#5F84A2", "#EDEBE6"),
            accessoryMetal = "#D49B8C"
        )
    )

    fun colorsForItem(item: ClothingItem, palette: ColourHarmonyPalette): ClothingColors = when (item.slot) {
        "top" -> palette.top
        "bottom" -> palette.bottom
        "outerwear" -> palette.outerwear
        "shoes" -> palette.shoes
        "dress" -> palette.dress
        else -> palette.top
    }

    fun assignOutfitColors(
        wornItems: List<ClothingItem>,
        palette: ColourHarmonyPalette
    ): Map<String, ClothingColors> =
        wornItems
            .filter { it.slot != "underwear" && it.slot != "bra" }
            .associate { item -> item.id to colorsForItem(item, palette) }
}
