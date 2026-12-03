package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.character.ClothingCatalog
import com.example.core.character.GarmentStyleSpec
import com.example.ui.CharacterUiState
import com.example.ui.CuratedLook
import com.example.ui.CuratedWardrobeCatalog
import com.example.ui.LookOccasion
import com.example.ui.Strings
import com.example.ui.WardrobeCatalogHelper
import com.example.ui.WardrobeCategory
import com.example.ui.theme.LuxuryColors
import com.example.ui.theme.MonoFont
import java.util.Locale

private val CURATED_SWATCHES = listOf(
    "#14151b", // Obsidian
    "#f4f5fa", // Ivory
    "#8b1e32", // Crimson
    "#0d5c46", // Emerald
    "#1e40af", // Cobalt
    "#db6b97", // Rose
    "#d9c3a3", // Champagne
    "#7c3aed", // Electric Violet
    "#e08a2c"  // Ochre
)

@Composable
fun ClothesTabContent(
    uiState: CharacterUiState,
    onSelectCategory: (WardrobeCategory) -> Unit,
    onSelectCutFilter: (String) -> Unit,
    onFocusGarment: (String) -> Unit,
    onApplyCuratedLook: (CuratedLook) -> Unit,
    onWearItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onSetClothColor: (String, String?, String?) -> Unit,
    onOpenStylistSheet: () -> Unit,
    onOpenColorPicker: (String, String, (String) -> Unit) -> Unit
) {
    val lang = uiState.lang
    val catalog = uiState.clothingCatalog
    val wornSet = remember(uiState.wornOutfit) { uiState.wornOutfit.toSet() }

    val isOutfitsTab = uiState.selectedCategory == WardrobeCategory.OUTFITS

    val curatedLooks = remember(uiState.selectedCutFilter, isOutfitsTab) {
        if (isOutfitsTab) CuratedWardrobeCatalog.looksForOccasion(uiState.selectedCutFilter)
        else emptyList()
    }

    val filteredItems = remember(
        catalog,
        uiState.selectedCategory,
        uiState.selectedCutFilter,
        uiState.sex,
        wornSet
    ) {
        WardrobeCatalogHelper.filterItems(
            catalog = catalog,
            category = uiState.selectedCategory,
            cutFilter = uiState.selectedCutFilter,
            sex = uiState.sex,
            wornIds = wornSet
        )
    }

    val wornNonUnderwear = remember(catalog, uiState.wornOutfit) {
        val byId = catalog?.items?.associateBy { it.id }.orEmpty()
        uiState.wornOutfit.mapNotNull { id ->
            val item = byId[id] ?: return@mapNotNull null
            if (item.slot == "underwear" || item.slot == "bra") null else item
        }
    }

    val focusedItem = remember(isOutfitsTab, filteredItems, wornNonUnderwear, uiState.focusedGarmentId, wornSet) {
        if (isOutfitsTab) {
            wornNonUnderwear.firstOrNull { it.id == uiState.focusedGarmentId }
                ?: wornNonUnderwear.firstOrNull()
        } else {
            filteredItems.firstOrNull { it.id == uiState.focusedGarmentId }
                ?: filteredItems.firstOrNull { it.id in wornSet }
                ?: filteredItems.firstOrNull()
        }
    }

    val filters = remember(uiState.selectedCategory) {
        WardrobeCatalogHelper.filtersForCategory(uiState.selectedCategory)
    }

    var editingDetailColor by remember(focusedItem?.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Bold editorial category title + quick AI Studio chip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = Strings.t(lang, uiState.selectedCategory.labelKey),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    modifier = Modifier.testTag("wardrobe_category_heading")
                )
            }

            Surface(
                onClick = onOpenStylistSheet,
                color = LuxuryColors.CardElevated,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .border(1.dp, LuxuryColors.VioletStart.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                    .testTag("wardrobe_open_studio_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = LuxuryColors.VioletBright,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = Strings.t(lang, "openStudio"),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }

        // Category pills strip (Dresses, Tops, Bottoms, Outerwear, Shoes, Underwear)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(WardrobeCategory.entries) { category ->
                val selected = category == uiState.selectedCategory
                val bg by animateColorAsState(
                    targetValue = if (selected) LuxuryColors.VioletStart else LuxuryColors.CardElevated,
                    label = "catPillBg"
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(bg)
                        .border(
                            1.dp,
                            if (selected) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
                            RoundedCornerShape(999.dp)
                        )
                        .clickable { onSelectCategory(category) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("category_${category.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = Strings.t(lang, category.labelKey),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        // Cut filter chips inside an obsidian pill bar
        Surface(
            color = LuxuryColors.PillBg,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(999.dp))
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(filters) { filterKey ->
                    val selected = uiState.selectedCutFilter == filterKey
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .then(
                                if (selected) {
                                    Modifier.background(
                                        Brush.horizontalGradient(
                                            listOf(LuxuryColors.VioletStart, LuxuryColors.VioletEnd)
                                        )
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSelectCutFilter(filterKey) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                            .testTag("filter_$filterKey"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = Strings.t(lang, "flt_$filterKey"),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Horizontal Outfit Sets or Garment Silhouette Carousel
        if (isOutfitsTab) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("outfit_carousel")
            ) {
                items(curatedLooks, key = { it.id }) { look ->
                    CuratedOutfitCard(
                        look = look,
                        sex = uiState.sex,
                        catalog = catalog,
                        isSelected = uiState.activeLookId == look.id,
                        lang = lang,
                        onClick = {
                            if (uiState.isReady && !uiState.isBusy) {
                                onApplyCuratedLook(look)
                            }
                        }
                    )
                }
            }

            if (wornNonUnderwear.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = Strings.t(lang, "outfitPiecesHint"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(wornNonUnderwear, key = { it.id }) { item ->
                            val isFocused = focusedItem?.id == item.id
                            val c = uiState.clothColors[item.id] ?: item.colors
                            val label = item.label[lang] ?: item.label["en"] ?: item.id
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isFocused) LuxuryColors.VioletStart.copy(alpha = 0.25f)
                                        else LuxuryColors.CardElevated
                                    )
                                    .border(
                                        width = if (isFocused) 1.5.dp else 1.dp,
                                        color = if (isFocused) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                    .clickable { onFocusGarment(item.id) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("outfit_piece_${item.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColorOrDefault(c.primary))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isFocused) Color.White else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("garment_carousel")
            ) {
                items(filteredItems, key = { it.id }) { item ->
                    val colors = uiState.clothColors[item.id] ?: item.colors
                    val style = uiState.clothStyles[item.id] ?: item.style
                    val itemLabel = item.label[lang] ?: item.label["en"] ?: item.id
                    GarmentSilhouetteCard(
                        item = item,
                        label = itemLabel,
                        primaryHex = colors.primary,
                        secondaryHex = colors.secondary,
                        styleSpec = style,
                        isSelected = focusedItem?.id == item.id,
                        isWorn = item.id in wornSet,
                        lang = lang,
                        onClick = {
                            if (uiState.isReady && !uiState.isBusy) {
                                if (item.id in wornSet) {
                                    if (focusedItem?.id == item.id) {
                                        onRemoveItem(item.id)
                                    } else {
                                        onFocusGarment(item.id)
                                    }
                                } else {
                                    onWearItem(item.id)
                                }
                            }
                        }
                    )
                }
            }
        }

        // Circular Colour Row + Primary/Detail Switcher + Custom Rainbow Wheel Trigger
        if (focusedItem != null) {
            val activeColors = uiState.clothColors[focusedItem.id] ?: focusedItem.colors
            val activeStyle: GarmentStyleSpec? = uiState.clothStyles[focusedItem.id] ?: focusedItem.style
            val supportsSecondary = focusedItem.colors.secondary != null ||
                (activeStyle != null && activeStyle.pattern != "solid")
            val activeHex = if (editingDetailColor && supportsSecondary) {
                activeColors.secondary ?: focusedItem.colors.secondary ?: "#ffffff"
            } else {
                activeColors.primary
            }

            val swatches = remember(focusedItem.id) {
                buildList {
                    add(focusedItem.colors.primary.lowercase(Locale.US))
                    focusedItem.colors.secondary?.lowercase(Locale.US)?.let { add(it) }
                    addAll(CURATED_SWATCHES)
                }.distinct()
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = Strings.t(lang, "colourTitle"),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Text(
                            text = activeHex.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFont,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (supportsSecondary) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(LuxuryColors.PillBg)
                                .border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(999.dp))
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ColorChannelPill(
                                label = Strings.t(lang, "clothPrimary"),
                                selected = !editingDetailColor,
                                onClick = { editingDetailColor = false }
                            )
                            ColorChannelPill(
                                label = Strings.t(lang, "detailColourTitle"),
                                selected = editingDetailColor,
                                onClick = { editingDetailColor = true }
                            )
                        }
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = PaddingValues(vertical = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(swatches) { hex ->
                        val isActive = activeHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (editingDetailColor && supportsSecondary) {
                                        onSetClothColor(focusedItem.id, null, hex)
                                    } else {
                                        onSetClothColor(focusedItem.id, hex, null)
                                    }
                                }
                                .testTag("swatch_${hex.removePrefix("#")}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isActive) 40.dp else 34.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (isActive) {
                                            Modifier.border(2.dp, LuxuryColors.VioletBright, CircleShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(if (isActive) 3.dp else 0.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColorOrDefault(hex))
                                    .border(
                                        width = if (isActive) 1.5.dp else 1.dp,
                                        color = if (isActive) Color.White else LuxuryColors.HairlineBorder,
                                        shape = CircleShape
                                    )
                            )
                        }
                    }

                    // Custom color picker circle (+)
                    item {
                        val itemName = focusedItem.label[lang] ?: focusedItem.label["en"] ?: focusedItem.id
                        val pickerLabel = if (editingDetailColor && supportsSecondary) {
                            "$itemName · ${Strings.t(lang, "clothSecondary")}"
                        } else {
                            "$itemName · ${Strings.t(lang, "clothPrimary")}"
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    onOpenColorPicker(pickerLabel, activeHex) { chosenHex ->
                                        if (editingDetailColor && supportsSecondary) {
                                            onSetClothColor(focusedItem.id, null, chosenHex)
                                        } else {
                                            onSetClothColor(focusedItem.id, chosenHex, null)
                                        }
                                    }
                                }
                                .testTag("cloth_custom_color_${focusedItem.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.sweepGradient(
                                            listOf(
                                                Color(0xFFF43F5E),
                                                Color(0xFFF59E0B),
                                                Color(0xFF10B981),
                                                Color(0xFF3B82F6),
                                                Color(0xFF8B5CF6),
                                                Color(0xFFF43F5E)
                                            )
                                        )
                                    )
                                    .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = Strings.t(lang, "colourTitle"),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CuratedOutfitCard(
    look: CuratedLook,
    sex: String,
    catalog: ClothingCatalog?,
    isSelected: Boolean,
    lang: String,
    onClick: () -> Unit
) {
    val itemIds = look.itemsForSex(sex)
    val byId = catalog?.items?.associateBy { it.id }.orEmpty()
    val accent = parseHexColorOrDefault(look.accentHex, LuxuryColors.VioletBright)
    val occasionLabel = when (look.occasion) {
        LookOccasion.NIGHTLIFE -> Strings.t(lang, "flt_nightlife")
        LookOccasion.BEACH -> Strings.t(lang, "flt_beach")
        LookOccasion.CASUAL -> Strings.t(lang, "flt_casual")
        LookOccasion.ALL -> ""
    }
    val piecePreview = itemIds.mapNotNull { id ->
        byId[id]?.label?.get(lang) ?: byId[id]?.label?.get("en") ?: id
    }.joinToString(" · ")
    val swatchColors = itemIds.mapNotNull { id ->
        val hex = look.colors[id]?.primary ?: byId[id]?.colors?.primary ?: return@mapNotNull null
        parseHexColorOrDefault(hex)
    }

    val shape = RoundedCornerShape(16.dp)
    Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .width(154.dp)
            .height(114.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (isSelected) Color(0xFF211B33) else LuxuryColors.CardElevated,
                        LuxuryColors.CardBg
                    )
                )
            )
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(10.dp)
            .testTag("outfit_card_${look.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent.copy(alpha = 0.22f))
                    .border(0.75.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = occasionLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color.White
                )
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(LuxuryColors.VioletStart)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = Strings.t(lang, "wearingBadge"),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White
                    )
                }
            } else {
                Text(
                    text = "${itemIds.size} ${Strings.t(lang, "piecesBadge")}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Stacked palette dots showing outfit garment colours
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (c in swatchColors) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = Strings.t(lang, look.labelKey),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = piecePreview,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ColorChannelPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) LuxuryColors.VioletStart else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
