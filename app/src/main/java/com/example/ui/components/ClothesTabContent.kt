package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.character.AccessorySelection
import com.example.core.character.AccessorySlot
import com.example.core.character.CatalogueCategory
import com.example.core.character.CatalogueHierarchy
import com.example.core.character.ClothingCatalog
import com.example.core.character.ClothingItem
import com.example.core.character.CollectionGender
import com.example.core.character.ColourHarmony
import com.example.core.character.ColourHarmonyPalette
import com.example.core.character.FabricMaterial
import com.example.core.character.FashionOccasion
import com.example.core.character.FashionSeason
import com.example.core.character.FashionTaxonomy
import com.example.core.character.GarmentCutDef
import com.example.core.character.GarmentFitMode
import com.example.core.character.GarmentStyleFamily
import com.example.core.character.GarmentTypeDef
import com.example.core.character.HairStyleSpec
import com.example.core.character.OutfitTemplate
import com.example.core.character.WashVariantDef
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.FindlytsColors
import com.example.ui.theme.LuxuryColors
import com.example.ui.theme.MonoFont
import java.util.Locale

private val QUICK_FILTER_STYLES = listOf(
    GarmentStyleFamily.CASUAL,
    GarmentStyleFamily.HOT,
    GarmentStyleFamily.SMART_CASUAL,
    GarmentStyleFamily.STREETWEAR,
    GarmentStyleFamily.FORMAL,
    GarmentStyleFamily.MINIMALIST,
    GarmentStyleFamily.LUXURY,
    GarmentStyleFamily.OLD_MONEY,
    GarmentStyleFamily.SPORTY,
    GarmentStyleFamily.RESORT,
    GarmentStyleFamily.EDGY,
    GarmentStyleFamily.Y2K
)

private val QUICK_FILTER_OCCASIONS = listOf(
    FashionOccasion.EVERYDAY,
    FashionOccasion.OFFICE,
    FashionOccasion.DATE_NIGHT,
    FashionOccasion.PARTY,
    FashionOccasion.NIGHTLIFE,
    FashionOccasion.BRUNCH,
    FashionOccasion.BEACH,
    FashionOccasion.HOLIDAY,
    FashionOccasion.GYM,
    FashionOccasion.FORMAL_EVENT
)

private val QUICK_SWATCHES = listOf(
    "#14161D", "#F2F3F7", "#2E3545", "#8B8175",
    "#C8B8A2", "#3B4A3F", "#7F2A33", "#1F3B5C", "#D4A373"
)

@Composable
fun ClothesTabContent(
    uiState: CharacterUiState,
    onSelectCollection: (CollectionGender) -> Unit,
    onSelectCatalogueCategory: (CatalogueCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectStyleFilter: (GarmentStyleFamily?) -> Unit,
    onSelectOccasionFilter: (FashionOccasion?) -> Unit,
    onSelectSeasonFilter: (FashionSeason?) -> Unit,
    onSelectMaterialFilter: (FabricMaterial?) -> Unit,
    onToggleFitOnlyFilter: (Boolean) -> Unit,
    onToggleSavedOnly: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onApplyTemplate: (OutfitTemplate) -> Unit,
    onOpenGarmentDetail: (String) -> Unit,
    onWearItem: (String) -> Unit,
    onSetFitMode: (String, GarmentFitMode) -> Unit,
    onSetClothColor: (String, String?, String?) -> Unit,
    onFocusGarment: (String) -> Unit,
    onOpenStylistSheet: () -> Unit,
    onSelectHairFilter: (String) -> Unit,
    onSetHair: (String?) -> Unit,
    onSetHairStyle: (String, HairStyleSpec) -> Unit,
    onResetHairStyle: (String) -> Unit,
    onSetAccessory: (AccessorySelection) -> Unit,
    onRemoveAccessory: (AccessorySlot) -> Unit,
    onClearAllAccessories: () -> Unit,
    onApplyColourHarmony: (ColourHarmonyPalette) -> Unit,
    onSelectGarmentType: (String) -> Unit,
    onApplyGarmentCut: (GarmentTypeDef, GarmentCutDef) -> Unit,
    onToggleTreatment: (String, String) -> Unit,
    onClearTreatments: (String) -> Unit,
    onApplyWash: (String, WashVariantDef) -> Unit,
    onOpenColorPicker: (String, String, (String) -> Unit) -> Unit,
    onSelectGarmentOnAvatar: (String) -> Unit = {}
) {
    val lang = uiState.lang
    val catalog = uiState.clothingCatalog
    val allItems = catalog?.items.orEmpty()
    val wornSet = remember(uiState.wornOutfit) { uiState.wornOutfit.toSet() }
    val collection = uiState.collectionGender
    val category = uiState.catalogueCategory
    val categories = remember(collection) { CatalogueCategory.forCollection(collection) }
    var showFilters by remember { mutableStateOf(false) }

    val activeFilterCount = listOfNotNull(
        uiState.filterStyle,
        uiState.filterOccasion,
        uiState.filterSeason,
        uiState.filterMaterial
    ).size + (if (uiState.filterFitOnly) 1 else 0) + (if (uiState.showSavedOnly) 1 else 0)

    val filteredTemplates = remember(collection, uiState.filterStyle, uiState.filterOccasion, uiState.filterSeason) {
        FashionTaxonomy.recommendTemplates(
            collection = collection,
            styleFilter = uiState.filterStyle,
            occasionFilter = uiState.filterOccasion,
            seasonFilter = uiState.filterSeason
        )
    }

    val featuredPieces = remember(allItems, collection) {
        FashionTaxonomy.featuredGarments(allItems, collection)
    }
    val newArrivals = remember(allItems, collection) {
        FashionTaxonomy.newArrivalGarments(allItems, collection)
    }
    val recentlyViewed = remember(allItems, uiState.recentlyViewedIds) {
        val byId = allItems.associateBy { it.id }
        uiState.recentlyViewedIds.mapNotNull { byId[it] }
    }

    val filteredItems = remember(
        allItems, collection, category, uiState.searchQuery,
        uiState.filterStyle, uiState.filterOccasion, uiState.filterSeason,
        uiState.filterMaterial, uiState.filterFitOnly, uiState.showSavedOnly,
        uiState.savedGarmentIds
    ) {
        val baseSaved = if (uiState.showSavedOnly) uiState.savedGarmentIds else null
        if (uiState.searchQuery.isNotBlank() && category == CatalogueCategory.FEATURED) {
            // Search across ALL categories in the active collection
            val targetSex = collection.toAvatarSex()
            val q = uiState.searchQuery.trim().lowercase(Locale.US)
            allItems.filter { item ->
                if (item.sex != null && item.sex != targetSex) return@filter false
                if (baseSaved != null && item.id !in baseSaved) return@filter false
                val meta = FashionTaxonomy.metadataFor(item)
                val en = item.label["en"].orEmpty().lowercase(Locale.US)
                val da = item.label["da"].orEmpty().lowercase(Locale.US)
                en.contains(q) || da.contains(q) ||
                    meta.subtype.lowercase(Locale.US).contains(q) ||
                    meta.originalCut.lowercase(Locale.US).contains(q) ||
                    meta.defaultMaterial.label.lowercase(Locale.US).contains(q) ||
                    meta.styles.any { it.label.lowercase(Locale.US).contains(q) }
            }
        } else {
            FashionTaxonomy.filterCatalog(
                items = allItems,
                collection = collection,
                category = category,
                searchQuery = uiState.searchQuery,
                styleFilter = uiState.filterStyle,
                occasionFilter = uiState.filterOccasion,
                seasonFilter = uiState.filterSeason,
                materialFilter = uiState.filterMaterial,
                onlyFitAdjustable = uiState.filterFitOnly,
                savedIds = baseSaved
            )
        }
    }

    val wornNonUnderwear = remember(allItems, uiState.wornOutfit) {
        val byId = allItems.associateBy { it.id }
        uiState.wornOutfit.mapNotNull { id ->
            val item = byId[id] ?: return@mapNotNull null
            if (item.slot == "underwear" || item.slot == "bra") null else item
        }
    }
    val focusedWornItem = remember(wornNonUnderwear, uiState.focusedGarmentId) {
        wornNonUnderwear.firstOrNull { it.id == uiState.focusedGarmentId } ?: wornNonUnderwear.firstOrNull()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Separate Men's / Women's Collection entry points
        StudioSegmentedPill(
            options = listOf(
                CollectionGender.MEN.id to Strings.t(lang, CollectionGender.MEN.labelKey),
                CollectionGender.WOMEN.id to Strings.t(lang, CollectionGender.WOMEN.labelKey)
            ),
            selectedKey = collection.id,
            tagPrefix = "collection",
            onSelect = { id -> onSelectCollection(CollectionGender.fromId(id)) }
        )

        // 2. Compact studio toolbar: Undo / Redo / Saved / Filters / Cloth Studio
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onUndo,
                    enabled = uiState.canUndo,
                    modifier = Modifier.testTag("outfit_undo_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = Strings.t(lang, "undoBtn"),
                        tint = if (uiState.canUndo) FindlytsColors.TextPrimary else FindlytsColors.TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onRedo,
                    enabled = uiState.canRedo,
                    modifier = Modifier.testTag("outfit_redo_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = Strings.t(lang, "redoBtn"),
                        tint = if (uiState.canRedo) FindlytsColors.TextPrimary else FindlytsColors.TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TouchPillChip(
                    label = if (activeFilterCount > 0) "${Strings.t(lang, "filtersBtn")} ($activeFilterCount)"
                    else Strings.t(lang, "filtersBtn"),
                    icon = Icons.Rounded.FilterList,
                    selected = showFilters || activeFilterCount > 0,
                    onClick = { showFilters = !showFilters },
                    modifier = Modifier.testTag("catalogue_filters_btn")
                )
                TouchPillChip(
                    label = Strings.t(lang, "openStudio"),
                    icon = Icons.Rounded.Tune,
                    selected = false,
                    unselectedColor = FindlytsColors.CardHover,
                    onClick = onOpenStylistSheet,
                    modifier = Modifier.testTag("wardrobe_open_studio_pill")
                )
            }
        }

        // 3. Search input
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            singleLine = true,
            placeholder = {
                Text(
                    text = Strings.t(lang, "searchGarments"),
                    style = MaterialTheme.typography.bodySmall,
                    color = FindlytsColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = FindlytsColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = Strings.t(lang, "clearFilters"),
                            tint = FindlytsColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = FindlytsColors.StrokeActive,
                unfocusedBorderColor = FindlytsColors.Stroke,
                focusedContainerColor = FindlytsColors.Card,
                unfocusedContainerColor = FindlytsColors.Card,
                focusedTextColor = FindlytsColors.TextPrimary,
                unfocusedTextColor = FindlytsColors.TextPrimary
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_garments_input")
        )

        // 4. Collapsible smart filters panel
        AnimatedVisibility(visible = showFilters) {
            StudioSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Strings.t(lang, "filtersBtn"),
                        style = MaterialTheme.typography.titleSmall,
                        color = FindlytsColors.TextPrimary
                    )
                    TextButton(
                        onClick = onClearFilters,
                        modifier = Modifier.testTag("filters_clear_btn")
                    ) {
                        Text(Strings.t(lang, "clearFilters"), color = FindlytsColors.TextSecondary)
                    }
                }

                // Saved + Fit-adjustable quick toggles
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TouchPillChip(
                        label = Strings.t(lang, "savedPiecesFilter"),
                        icon = if (uiState.showSavedOnly) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        selected = uiState.showSavedOnly,
                        onClick = { onToggleSavedOnly(!uiState.showSavedOnly) },
                        modifier = Modifier.testTag("filter_saved_only")
                    )
                    TouchPillChip(
                        label = Strings.t(lang, "fitAdjustableOnly"),
                        selected = uiState.filterFitOnly,
                        onClick = { onToggleFitOnlyFilter(!uiState.filterFitOnly) },
                        modifier = Modifier.testTag("filter_fit_only")
                    )
                }

                Text(
                    text = Strings.t(lang, "styleFilterLabel"),
                    style = MaterialTheme.typography.labelMedium,
                    color = FindlytsColors.TextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_FILTER_STYLES.forEach { st ->
                        val active = uiState.filterStyle == st
                        TouchPillChip(
                            label = st.label,
                            selected = active,
                            onClick = { onSelectStyleFilter(if (active) null else st) },
                            modifier = Modifier.testTag("filter_style_${st.id}")
                        )
                    }
                }

                Text(
                    text = Strings.t(lang, "occasionFilterLabel"),
                    style = MaterialTheme.typography.labelMedium,
                    color = FindlytsColors.TextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_FILTER_OCCASIONS.forEach { occ ->
                        val active = uiState.filterOccasion == occ
                        TouchPillChip(
                            label = occ.label,
                            selected = active,
                            onClick = { onSelectOccasionFilter(if (active) null else occ) },
                            modifier = Modifier.testTag("filter_occasion_${occ.id}")
                        )
                    }
                }

                Text(
                    text = Strings.t(lang, "materialFilterLabel"),
                    style = MaterialTheme.typography.labelMedium,
                    color = FindlytsColors.TextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        FabricMaterial.COTTON, FabricMaterial.DENIM, FabricMaterial.LINEN,
                        FabricMaterial.WOOL, FabricMaterial.LEATHER, FabricMaterial.SATIN,
                        FabricMaterial.SILK, FabricMaterial.CHIFFON
                    ).forEach { mat ->
                        val active = uiState.filterMaterial == mat
                        TouchPillChip(
                            label = mat.label,
                            selected = active,
                            onClick = { onSelectMaterialFilter(if (active) null else mat) },
                            modifier = Modifier.testTag("filter_material_${mat.id}")
                        )
                    }
                }
            }
        }

        // 5. Collection-specific category navigation
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(end = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(categories, key = { it.id }) { cat ->
                TouchPillChip(
                    label = Strings.t(lang, cat.labelKey),
                    selected = cat == category,
                    onClick = { onSelectCatalogueCategory(cat) },
                    modifier = Modifier.testTag("category_${cat.id}")
                )
            }
        }

        val isHierarchicalBrowse = category != CatalogueCategory.FEATURED &&
            category != CatalogueCategory.ACCESSORIES &&
            category != CatalogueCategory.HAIRSTYLES &&
            uiState.searchQuery.isBlank() &&
            !uiState.showSavedOnly &&
            CatalogueHierarchy.typesFor(collection, category).isNotEmpty()

        // 6. Direct-on-avatar customisation hint (no global customisation panel inside the catalogue)
        if (wornNonUnderwear.isNotEmpty() &&
            category != CatalogueCategory.HAIRSTYLES &&
            category != CatalogueCategory.ACCESSORIES &&
            !isHierarchicalBrowse
        ) {
            Surface(
                color = FindlytsColors.Card,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, FindlytsColors.Stroke),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tap_avatar_catalogue_hint")
            ) {
                Text(
                    text = Strings.t(lang, "tapAvatarHint"),
                    style = MaterialTheme.typography.bodySmall,
                    color = FindlytsColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }

        // 7. Body content based on active category
        when {
            category == CatalogueCategory.ACCESSORIES -> {
                AccessoriesSection(
                    uiState = uiState,
                    onSetAccessory = onSetAccessory,
                    onRemoveAccessory = onRemoveAccessory,
                    onClearAllAccessories = onClearAllAccessories
                )
            }

            category == CatalogueCategory.HAIRSTYLES -> {
                HairStudioSection(
                    uiState = uiState,
                    onSelectHairFilter = onSelectHairFilter,
                    onSetHair = onSetHair,
                    onSetHairStyle = onSetHairStyle,
                    onResetHairStyle = onResetHairStyle
                )
            }

            category == CatalogueCategory.FEATURED && uiState.searchQuery.isBlank() -> {
                // Featured 13 Outfit Templates (Casual & Hot first-class)
                SectionHeading(Strings.t(lang, "featuredLooksTitle"))
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("outfit_carousel")
                ) {
                    filteredTemplates.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { tpl ->
                                OutfitTemplateCard(
                                    template = tpl,
                                    collection = collection,
                                    catalog = catalog,
                                    isSelected = uiState.activeTemplateId == tpl.id,
                                    lang = lang,
                                    onClick = {
                                        if (uiState.isReady && !uiState.isBusy) {
                                            onApplyTemplate(tpl)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size < 2) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                // Featured Pieces horizontal shelf
                if (featuredPieces.isNotEmpty()) {
                    HorizontalDivider(color = FindlytsColors.Stroke)
                    SectionHeading(Strings.t(lang, "featuredGarmentsTitle"))
                    HorizontalGarmentShelf(
                        items = featuredPieces,
                        uiState = uiState,
                        wornSet = wornSet,
                        onTapItem = { id ->
                            if (id in wornSet) onSelectGarmentOnAvatar(id) else {
                                onWearItem(id)
                                onFocusGarment(id)
                            }
                        }
                    )
                }

                // New Arrivals horizontal shelf
                if (newArrivals.isNotEmpty()) {
                    SectionHeading(Strings.t(lang, "newArrivalsTitle"))
                    HorizontalGarmentShelf(
                        items = newArrivals,
                        uiState = uiState,
                        wornSet = wornSet,
                        onTapItem = { id ->
                            if (id in wornSet) onSelectGarmentOnAvatar(id) else {
                                onWearItem(id)
                                onFocusGarment(id)
                            }
                        }
                    )
                }

                // Recently Viewed shelf
                if (recentlyViewed.isNotEmpty()) {
                    SectionHeading(Strings.t(lang, "recentlyViewedTitle"))
                    HorizontalGarmentShelf(
                        items = recentlyViewed,
                        uiState = uiState,
                        wornSet = wornSet,
                        onTapItem = { id ->
                            if (id in wornSet) onSelectGarmentOnAvatar(id) else onOpenGarmentDetail(id)
                        }
                    )
                }
            }

            category != CatalogueCategory.FEATURED &&
                category != CatalogueCategory.ACCESSORIES &&
                category != CatalogueCategory.HAIRSTYLES &&
                uiState.searchQuery.isBlank() &&
                !uiState.showSavedOnly &&
                CatalogueHierarchy.typesFor(collection, category).isNotEmpty() -> {
                HierarchicalCatalogueSection(
                    uiState = uiState,
                    collection = collection,
                    category = category,
                    onSelectType = onSelectGarmentType,
                    onApplyCut = onApplyGarmentCut,
                    onToggleTreatment = onToggleTreatment,
                    onClearTreatments = onClearTreatments,
                    onApplyWash = onApplyWash,
                    onSetFitMode = onSetFitMode
                )
            }

            else -> {
                if (filteredItems.isEmpty()) {
                    StudioSectionCard {
                        Text(
                            text = Strings.t(lang, "emptyFilterTitle"),
                            style = MaterialTheme.typography.titleSmall,
                            color = FindlytsColors.TextPrimary
                        )
                        Text(
                            text = Strings.t(lang, "emptyFilterHint"),
                            style = MaterialTheme.typography.bodySmall,
                            color = FindlytsColors.TextSecondary
                        )
                        if (activeFilterCount > 0 || uiState.searchQuery.isNotBlank()) {
                            TouchPillChip(
                                label = Strings.t(lang, "clearFilters"),
                                selected = false,
                                onClick = onClearFilters
                            )
                        }
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("garment_carousel")
                    ) {
                        filteredItems.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { item ->
                                    val colors = uiState.clothColors[item.id] ?: item.colors
                                    val style = uiState.clothStyles[item.id] ?: item.style
                                    val itemLabel = item.label[lang] ?: item.label["en"] ?: item.id
                                    GarmentSilhouetteCard(
                                        item = item,
                                        label = itemLabel,
                                        primaryHex = colors.primary,
                                        secondaryHex = colors.secondary,
                                        styleSpec = style,
                                        isSelected = focusedWornItem?.id == item.id,
                                        isWorn = item.id in wornSet,
                                        lang = lang,
                                        onClick = {
                                            if (uiState.isReady && !uiState.isBusy) {
                                                if (item.id in wornSet) {
                                                    onSelectGarmentOnAvatar(item.id)
                                                } else {
                                                    onWearItem(item.id)
                                                    onFocusGarment(item.id)
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = FindlytsColors.TextPrimary,
        modifier = Modifier.padding(top = 2.dp)
    )
}

@Composable
private fun HorizontalGarmentShelf(
    items: List<ClothingItem>,
    uiState: CharacterUiState,
    wornSet: Set<String>,
    onTapItem: (String) -> Unit
) {
    val lang = uiState.lang
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(end = 8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(items, key = { it.id }) { item ->
            val colors = uiState.clothColors[item.id] ?: item.colors
            val style = uiState.clothStyles[item.id] ?: item.style
            val label = item.label[lang] ?: item.label["en"] ?: item.id
            GarmentSilhouetteCard(
                item = item,
                label = label,
                primaryHex = colors.primary,
                secondaryHex = colors.secondary,
                styleSpec = style,
                isSelected = uiState.focusedGarmentId == item.id,
                isWorn = item.id in wornSet,
                lang = lang,
                onClick = { onTapItem(item.id) },
                modifier = Modifier.width(116.dp)
            )
        }
    }
}

@Composable
private fun OutfitTemplateCard(
    template: OutfitTemplate,
    collection: CollectionGender,
    catalog: ClothingCatalog?,
    isSelected: Boolean,
    lang: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val itemIds = template.itemsFor(collection)
    val byId = remember(catalog) { catalog?.items?.associateBy { it.id }.orEmpty() }
    val isHot = template.styleFamily == GarmentStyleFamily.HOT
    val isCasual = template.styleFamily == GarmentStyleFamily.CASUAL
    val tagTint = when {
        isHot -> FindlytsColors.HotTag
        isCasual -> FindlytsColors.CasualTag
        else -> FindlytsColors.TextSecondary
    }
    val piecePreview = itemIds.mapNotNull { id ->
        byId[id]?.label?.get(lang) ?: byId[id]?.label?.get("en") ?: id
    }.joinToString(" · ")
    val swatchColors = itemIds.mapNotNull { id ->
        val hex = template.colors[id]?.primary ?: byId[id]?.colors?.primary ?: return@mapNotNull null
        parseHexColorOrDefault(hex)
    }

    val shape = RoundedCornerShape(14.dp)
    Surface(
        color = if (isSelected) FindlytsColors.CardHover else FindlytsColors.Card,
        shape = shape,
        border = BorderStroke(
            width = if (isSelected) 1.4.dp else 1.dp,
            color = if (isSelected) FindlytsColors.StrokeActive else FindlytsColors.Stroke
        ),
        modifier = modifier
            .height(114.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("outfit_card_${template.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = template.styleFamily.label.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        letterSpacing = 0.4.sp
                    ),
                    color = tagTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isSelected) {
                    Text(
                        text = Strings.t(lang, "wearingBadge"),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = FindlytsColors.Accent
                    )
                } else {
                    Text(
                        text = "${itemIds.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FindlytsColors.TextMuted
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                swatchColors.take(4).forEach { c ->
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = FindlytsColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = piecePreview,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = FindlytsColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
