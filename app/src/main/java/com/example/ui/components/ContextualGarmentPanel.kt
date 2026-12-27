package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.core.character.CatalogueHierarchy
import com.example.core.character.ClothingItem
import com.example.core.character.FabricMaterial
import com.example.core.character.FashionTaxonomy
import com.example.core.character.GarmentCutDef
import com.example.core.character.GarmentFitMode
import com.example.core.character.GarmentStyleSpec
import com.example.core.character.GarmentStyler
import com.example.core.character.GarmentTypeDef
import com.example.core.character.TreatmentKind
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.FindlytsColors
import com.example.ui.theme.MonoFont
import java.util.Locale
import kotlin.math.roundToInt

private val CTX_COLOR_SWATCHES = listOf(
    "#14161D", "#F2F3F7", "#2E3545", "#8B8175",
    "#C8B8A2", "#3B4A3F", "#7F2A33", "#1F3B5C",
    "#D4A373", "#52525B", "#6B442A", "#2C5E5A"
)

private val CTX_ACCENT_SWATCHES = listOf(
    "#F2F3F7", "#14161D", "#C8B8A2", "#D4A373",
    "#7F2A33", "#1F3B5C", "#52525B", "#9A8F82"
)

private const val SHOE_BASE_EU = 41
private const val SHOE_MIN_EU = 36
private const val SHOE_MAX_EU = 47
private const val SHOE_STEP_DELTA = 0.015f

/**
 * Contextual customisation panel shown ONLY for the worn garment currently selected directly
 * on the 3D avatar (or via the Worn Layers switcher). Shows strictly the options supported by
 * that garment: clothing controls vs. footwear sizing/width/sole controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContextualGarmentPanel(
    item: ClothingItem,
    uiState: CharacterUiState,
    wornLayers: List<ClothingItem>,
    onSelectGarment: (String) -> Unit,
    onClose: () -> Unit,
    onFocusCamera: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onSetFitMode: (String, GarmentFitMode) -> Unit,
    onSetClothColor: (String, String?, String?) -> Unit,
    onSetMaterial: (String, FabricMaterial) -> Unit,
    onSetPattern: (String, String) -> Unit,
    onToggleTreatment: (String, String) -> Unit,
    onClearTreatments: (String) -> Unit,
    onApplyCut: (GarmentTypeDef, GarmentCutDef) -> Unit,
    onSetShoeSize: (String, Float) -> Unit,
    onSetShoeWidth: (String, String) -> Unit,
    onSetShoeSoleVariant: (String, String) -> Unit,
    onOpenColorPicker: (String, String, (String) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    applyNavBarInsets: Boolean = false
) {
    val lang = uiState.lang
    val isFootwear = item.slot == "shoes"
    val meta = remember(item.id) { FashionTaxonomy.metadataFor(item) }
    val itemName = item.label[lang] ?: item.label["en"] ?: item.id
    val activeColors = uiState.clothColors[item.id] ?: item.colors
    val activeStyle = uiState.clothStyles[item.id] ?: item.style ?: GarmentStyleSpec()
    val currentFit = uiState.garmentFits[item.id] ?: GarmentFitMode.DEFAULT
    val currentMaterial = uiState.garmentMaterials[item.id] ?: meta.defaultMaterial
    val activeTreatments = uiState.selectedTreatments[item.id].orEmpty()
    val garmentType = remember(item.id) { CatalogueHierarchy.typeForItem(item.id) }
    val applicableTreatments = remember(garmentType?.id) {
        garmentType?.let { CatalogueHierarchy.treatmentsForType(it.id) }.orEmpty()
    }
    // Preserve garment identity: only show cut variants backed by THIS exact base garment item.
    val compatibleCuts = remember(garmentType?.id, uiState.collectionGender, item.id) {
        garmentType?.let { t ->
            CatalogueHierarchy.cutsFor(t, uiState.collectionGender).filter { it.baseItemId == item.id }
        }.orEmpty()
    }
    val activeCutId = uiState.selectedCuts[item.id]

    Surface(
        color = FindlytsColors.Surface,
        contentColor = FindlytsColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = BorderStroke(1.dp, FindlytsColors.Stroke),
        modifier = modifier
            .fillMaxWidth()
            .testTag("contextual_garment_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (applyNavBarInsets) Modifier.navigationBarsPadding() else Modifier)
        ) {
            // Handle bar accent for bottom-docked panel feel
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(FindlytsColors.StrokeActive.copy(alpha = 0.28f))
                )
            }

            // Sticky Header: selected garment identity + Focus / Remove / Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(parseHexColorOrDefault(activeColors.primary))
                        .border(1.dp, FindlytsColors.StrokeActive.copy(alpha = 0.6f), CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = itemName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = FindlytsColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("ctx_garment_name")
                    )
                    Text(
                        text = "${Strings.t(lang, "selectedGarmentBadge")} · ${meta.subtype} · L${item.layer}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FindlytsColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { onFocusCamera(item.id) },
                    modifier = Modifier.testTag("ctx_focus_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = Strings.t(lang, "focusCameraBtn"),
                        tint = FindlytsColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { onRemoveItem(item.id) },
                    modifier = Modifier.testTag("ctx_remove_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = Strings.t(lang, "removeFromLookBtn"),
                        tint = FindlytsColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("ctx_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = Strings.t(lang, "close"),
                        tint = FindlytsColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            HorizontalDivider(color = FindlytsColors.Stroke)

            // Scrollable contextual controls body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick layer switcher for overlapping / obscured garments
                if (wornLayers.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = Strings.t(lang, "switchLayerLabel"),
                            style = MaterialTheme.typography.labelSmall,
                            color = FindlytsColors.TextMuted
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            wornLayers.forEach { layerItem ->
                                val isCurrent = layerItem.id == item.id
                                val layerColor = uiState.clothColors[layerItem.id]?.primary ?: layerItem.colors.primary
                                val layerLabel = layerItem.label[lang] ?: layerItem.label["en"] ?: layerItem.id
                                Surface(
                                    color = if (isCurrent) FindlytsColors.Accent else FindlytsColors.Card,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isCurrent) FindlytsColors.Accent else FindlytsColors.Stroke
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .defaultMinSize(minHeight = 36.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { onSelectGarment(layerItem.id) }
                                        .testTag("ctx_switch_layer_${layerItem.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(parseHexColorOrDefault(layerColor))
                                                .border(
                                                    0.75.dp,
                                                    if (isCurrent) FindlytsColors.OnAccent.copy(alpha = 0.35f)
                                                    else FindlytsColors.StrokeActive.copy(alpha = 0.45f),
                                                    CircleShape
                                                )
                                        )
                                        Text(
                                            text = layerLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isCurrent) FindlytsColors.OnAccent else FindlytsColors.TextSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isFootwear) {
                    // FOOTWEAR-SPECIFIC CONTROLS (no Fit Tight/Normal/Loose)
                    val euSize = (SHOE_BASE_EU + (activeStyle.shoeSize / SHOE_STEP_DELTA).roundToInt())
                        .coerceIn(SHOE_MIN_EU, SHOE_MAX_EU)

                    CtxSectionBlock(title = Strings.t(lang, "shoeSizeLabel")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                color = FindlytsColors.Card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, FindlytsColors.Stroke),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    IconButton(
                                        onClick = {
                                            val nextEu = (euSize - 1).coerceAtLeast(SHOE_MIN_EU)
                                            onSetShoeSize(item.id, (nextEu - SHOE_BASE_EU) * SHOE_STEP_DELTA)
                                        },
                                        enabled = euSize > SHOE_MIN_EU,
                                        modifier = Modifier.testTag("ctx_shoe_size_dec")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Remove,
                                            contentDescription = "Decrease shoe size",
                                            tint = if (euSize > SHOE_MIN_EU) FindlytsColors.TextPrimary else FindlytsColors.TextMuted
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "EU $euSize",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = MonoFont,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = FindlytsColors.TextPrimary,
                                            modifier = Modifier.testTag("ctx_shoe_size_value")
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val nextEu = (euSize + 1).coerceAtMost(SHOE_MAX_EU)
                                            onSetShoeSize(item.id, (nextEu - SHOE_BASE_EU) * SHOE_STEP_DELTA)
                                        },
                                        enabled = euSize < SHOE_MAX_EU,
                                        modifier = Modifier.testTag("ctx_shoe_size_inc")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Increase shoe size",
                                            tint = if (euSize < SHOE_MAX_EU) FindlytsColors.TextPrimary else FindlytsColors.TextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    CtxSectionBlock(title = Strings.t(lang, "shoeWidthLabel")) {
                        CtxSegmentedRow(
                            options = listOf(
                                "narrow" to Strings.t(lang, "shoeWidthNarrow"),
                                "standard" to Strings.t(lang, "shoeWidthStandard"),
                                "wide" to Strings.t(lang, "shoeWidthWide")
                            ),
                            selectedId = activeStyle.shoeWidth.lowercase(Locale.US),
                            tagPrefix = "ctx_shoe_width",
                            onSelect = { onSetShoeWidth(item.id, it) }
                        )
                    }

                    CtxSectionBlock(title = Strings.t(lang, "shoeSoleLabel")) {
                        CtxSegmentedRow(
                            options = listOf(
                                "standard" to Strings.t(lang, "shoeSoleStandard"),
                                "chunky" to Strings.t(lang, "shoeSoleChunky"),
                                "low_profile" to Strings.t(lang, "shoeSoleLow")
                            ),
                            selectedId = activeStyle.shoeSoleVariant.lowercase(Locale.US),
                            tagPrefix = "ctx_shoe_sole",
                            onSelect = { onSetShoeSoleVariant(item.id, it) }
                        )
                    }
                } else {
                    // CLOTHING-SPECIFIC: Fit (Tight | Normal | Loose)
                    if (meta.supportsFit) {
                        CtxSectionBlock(title = Strings.t(lang, "fitTitle")) {
                            CtxSegmentedRow(
                                options = GarmentFitMode.entries.map { it.id to Strings.t(lang, it.labelKey) },
                                selectedId = currentFit.id,
                                tagPrefix = "ctx_fit",
                                onSelect = { modeId -> onSetFitMode(item.id, GarmentFitMode.fromId(modeId)) }
                            )
                        }
                    }
                }

                // Colour (Primary) + Custom Wheel
                CtxSectionBlock(title = Strings.t(lang, "colourTitle")) {
                    val primarySwatches = remember(item.id) {
                        (listOf(item.colors.primary.lowercase(Locale.US)) +
                            CTX_COLOR_SWATCHES.map { it.lowercase(Locale.US) }).distinct()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        primarySwatches.forEach { hex ->
                            val selected = activeColors.primary.equals(hex, ignoreCase = true)
                            CtxSwatchButton(
                                hex = hex,
                                selected = selected,
                                contentDescription = hex,
                                tag = "ctx_color_${hex.removePrefix("#")}",
                                onClick = { onSetClothColor(item.id, hex, null) }
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    onOpenColorPicker(itemName, activeColors.primary) { chosen ->
                                        onSetClothColor(item.id, chosen, null)
                                    }
                                }
                                .testTag("ctx_color_custom")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.sweepGradient(
                                            listOf(
                                                Color(0xFFE07A5F),
                                                Color(0xFFE5B567),
                                                Color(0xFF7DD3C0),
                                                Color(0xFF7AA2F7),
                                                Color(0xFFE07A5F)
                                            )
                                        )
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = Strings.t(lang, "colourTitle"),
                                    tint = FindlytsColors.OnAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Detail / Accent / Sole colour when supported by garment
                if (item.colors.secondary != null) {
                    val currentSecondary = activeColors.secondary ?: item.colors.secondary.orEmpty()
                    CtxSectionBlock(title = Strings.t(lang, "detailColorLabel")) {
                        val accentSwatches = remember(item.id) {
                            (listOfNotNull(item.colors.secondary?.lowercase(Locale.US)) +
                                CTX_ACCENT_SWATCHES.map { it.lowercase(Locale.US) }).distinct()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            accentSwatches.forEach { hex ->
                                CtxSwatchButton(
                                    hex = hex,
                                    selected = currentSecondary.equals(hex, ignoreCase = true),
                                    contentDescription = "Accent $hex",
                                    tag = "ctx_accent_${hex.removePrefix("#")}",
                                    onClick = { onSetClothColor(item.id, null, hex) }
                                )
                            }
                        }
                    }
                }

                // Fabric / Material selector
                if (meta.supportedMaterials.size > 1) {
                    CtxSectionBlock(title = Strings.t(lang, "materialLabel")) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            meta.supportedMaterials.forEach { mat ->
                                TouchPillChip(
                                    label = mat.label,
                                    selected = currentMaterial == mat,
                                    onClick = { onSetMaterial(item.id, mat) },
                                    selectedColor = FindlytsColors.Accent,
                                    selectedBorder = FindlytsColors.Accent,
                                    unselectedColor = FindlytsColors.Card,
                                    modifier = Modifier.testTag("ctx_material_${mat.id}")
                                )
                            }
                        }
                    }
                }

                if (!isFootwear) {
                    // Style Treatments (multi-select real 3D cut-outs & washes)
                    if (applicableTreatments.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Style Treatments",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = FindlytsColors.TextSecondary
                                )
                                if (activeTreatments.isNotEmpty()) {
                                    TextButton(
                                        onClick = { onClearTreatments(item.id) },
                                        modifier = Modifier.testTag("ctx_treatments_clear")
                                    ) {
                                        Text(
                                            text = "Classic",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FindlytsColors.TextSecondary
                                        )
                                    }
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                applicableTreatments.forEach { tr ->
                                    val isOn = tr.id in activeTreatments
                                    val isCut = tr.kind == TreatmentKind.GEOMETRY_CUTOUT
                                    Surface(
                                        color = if (isOn) FindlytsColors.Accent else FindlytsColors.Card,
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = if (isOn) FindlytsColors.Accent else FindlytsColors.Stroke
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .defaultMinSize(minHeight = 36.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { onToggleTreatment(item.id, tr.id) }
                                            .testTag("ctx_treatment_${tr.id}")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) {
                                            if (isCut) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentCut,
                                                    contentDescription = "3D Cut",
                                                    tint = if (isOn) FindlytsColors.OnAccent else FindlytsColors.TextSecondary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            } else if (isOn) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = FindlytsColors.OnAccent,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                            Text(
                                                text = tr.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (isOn) FindlytsColors.OnAccent else FindlytsColors.TextSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Pattern variants (for fit-supporting clothing)
                    if (meta.supportsFit) {
                        CtxSectionBlock(title = Strings.t(lang, "patternLabel")) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GarmentStyler.PATTERN_IDS.forEach { patId ->
                                    val patLabel = patId.replace("_", " ").replaceFirstChar { it.uppercase() }
                                    TouchPillChip(
                                        label = patLabel,
                                        selected = activeStyle.pattern == patId,
                                        onClick = { onSetPattern(item.id, patId) },
                                        selectedColor = FindlytsColors.Accent,
                                        selectedBorder = FindlytsColors.Accent,
                                        unselectedColor = FindlytsColors.Card,
                                        modifier = Modifier.testTag("ctx_pattern_$patId")
                                    )
                                }
                            }
                        }
                    }

                    // Cut variants preserving THIS garment's base identity
                    if (compatibleCuts.size > 1 && garmentType != null) {
                        CtxSectionBlock(title = "Cut & Silhouette") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                compatibleCuts.forEach { cut ->
                                    val isSelected = activeCutId == cut.id
                                    TouchPillChip(
                                        label = cut.label,
                                        selected = isSelected,
                                        onClick = { onApplyCut(garmentType, cut) },
                                        selectedColor = FindlytsColors.Accent,
                                        selectedBorder = FindlytsColors.Accent,
                                        unselectedColor = FindlytsColors.Card,
                                        modifier = Modifier.testTag("ctx_cut_${cut.id}")
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun CtxSectionBlock(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = FindlytsColors.TextSecondary
        )
        content()
    }
}

@Composable
private fun CtxSegmentedRow(
    options: List<Pair<String, String>>,
    selectedId: String,
    tagPrefix: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(FindlytsColors.Canvas)
            .border(1.dp, FindlytsColors.Stroke, RoundedCornerShape(999.dp))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { (id, label) ->
            val selected = selectedId == id
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) FindlytsColors.Accent else Color.Transparent)
                    .clickable { onSelect(id) }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("${tagPrefix}_$id")
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) FindlytsColors.OnAccent else FindlytsColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CtxSwatchButton(
    hex: String,
    selected: Boolean,
    contentDescription: String,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(
            modifier = Modifier
                .size(if (selected) 34.dp else 28.dp)
                .clip(CircleShape)
                .background(parseHexColorOrDefault(hex))
                .border(
                    width = if (selected) 2.2.dp else 1.dp,
                    color = if (selected) FindlytsColors.Accent else FindlytsColors.Stroke,
                    shape = CircleShape
                )
        )
    }
}
