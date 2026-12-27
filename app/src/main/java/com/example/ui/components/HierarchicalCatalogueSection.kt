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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.character.CatalogueCategory
import com.example.core.character.CatalogueHierarchy
import com.example.core.character.CollectionGender
import com.example.core.character.GarmentCutDef
import com.example.core.character.GarmentFitMode
import com.example.core.character.GarmentTypeDef
import com.example.core.character.TreatmentKind
import com.example.core.character.WashVariantDef
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.FindlytsColors
import com.example.ui.theme.MonoFont
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HierarchicalCatalogueSection(
    uiState: CharacterUiState,
    collection: CollectionGender,
    category: CatalogueCategory,
    onSelectType: (String) -> Unit,
    onApplyCut: (GarmentTypeDef, GarmentCutDef) -> Unit,
    onToggleTreatment: (String, String) -> Unit,
    onClearTreatments: (String) -> Unit,
    onApplyWash: (String, WashVariantDef) -> Unit,
    onSetFitMode: (String, GarmentFitMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = uiState.lang
    val types = remember(collection, category) {
        CatalogueHierarchy.typesFor(collection, category)
    }
    if (types.isEmpty()) return

    val activeType = remember(types, uiState.selectedGarmentTypeId) {
        types.firstOrNull { it.id == uiState.selectedGarmentTypeId } ?: types.first()
    }
    val cuts = remember(activeType, collection) {
        CatalogueHierarchy.cutsFor(activeType, collection)
    }

    // Active worn piece belonging to this garment type (if any)
    val wornSet = remember(uiState.wornOutfit) { uiState.wornOutfit.toSet() }
    val activeBaseItemId = remember(activeType, uiState.focusedGarmentId, wornSet) {
        uiState.focusedGarmentId?.takeIf { it in activeType.baseItemIds }
            ?: activeType.baseItemIds.firstOrNull { it in wornSet }
            ?: activeType.baseItemIds.firstOrNull()
    }
    val activeCutId = activeBaseItemId?.let { uiState.selectedCuts[it] }
    val activeCut = remember(cuts, activeCutId) {
        cuts.firstOrNull { it.id == activeCutId }
    }
    val activeTreatments = activeBaseItemId?.let { uiState.selectedTreatments[it].orEmpty() }.orEmpty()
    val applicableTreatments = remember(activeType.id) {
        CatalogueHierarchy.treatmentsForType(activeType.id)
    }
    val activeFit = activeBaseItemId?.let { uiState.garmentFits[it] } ?: GarmentFitMode.DEFAULT
    val activeColors = activeBaseItemId?.let { uiState.clothColors[it] }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Level 1 > 2 > 3 breadcrumb header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${Strings.t(lang, collection.labelKey)} › ${Strings.t(lang, category.labelKey)} › ${activeType.label}",
                style = MaterialTheme.typography.labelMedium,
                color = FindlytsColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${cuts.size} cuts",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFont,
                color = FindlytsColors.TextMuted
            )
        }

        // Level 3: Garment Type switcher strip (e.g. Jeans, Trousers, Cargo Pants, Shorts, Skirts)
        if (types.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                types.forEach { t ->
                    val typeCutCount = CatalogueHierarchy.cutsFor(t, collection).size
                    TouchPillChip(
                        label = "${t.label} ($typeCutCount)",
                        selected = t.id == activeType.id,
                        onClick = { onSelectType(t.id) },
                        modifier = Modifier.testTag("garment_type_${t.id}")
                    )
                }
            }
        }

        // Level 4: Fashion Cuts & Silhouettes grid (all 20 Jeans cuts!)
        Text(
            text = "Cut & Silhouette",
            style = MaterialTheme.typography.titleSmall,
            color = FindlytsColors.TextPrimary
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cuts_grid_${activeType.id}")
        ) {
            cuts.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { cut ->
                        val isSelected = activeCutId == cut.id && cut.baseItemId in wornSet
                        CutSilhouetteCard(
                            cut = cut,
                            isSelected = isSelected,
                            onClick = { onApplyCut(activeType, cut) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size < 2) Spacer(Modifier.weight(1f))
                }
            }
        }

        // Level 5, 6 & 7: Reusable Style Treatments + Wash Variants + Fit (strictly separate from cut)
        if (activeBaseItemId != null) {
            val isBaseWorn = activeBaseItemId in wornSet
            StudioSectionCard {
                // Header with base garment identity + active treatment count
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeCut?.label ?: activeType.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = FindlytsColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isBaseWorn) {
                                "Base: $activeBaseItemId · ${activeTreatments.size} treatments"
                            } else {
                                "Tap any cut above to try on 3D avatar"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFont,
                            color = FindlytsColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                    if (activeTreatments.isNotEmpty()) {
                        TextButton(
                            onClick = { onClearTreatments(activeBaseItemId) },
                            modifier = Modifier.testTag("treatments_clear_btn")
                        ) {
                            Text("Classic", color = FindlytsColors.TextSecondary)
                        }
                    }
                }

                // Level 5: Multi-select Style Treatments (Real 3D Cut-Outs + Stackable Shader Washes)
                if (applicableTreatments.isNotEmpty()) {
                    Text(
                        text = "Style Treatments",
                        style = MaterialTheme.typography.labelMedium,
                        color = FindlytsColors.TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("treatments_flow")
                    ) {
                        // Classic / clean pill
                        TreatmentPill(
                            label = "Classic / Clean",
                            isGeometry = false,
                            selected = activeTreatments.isEmpty(),
                            enabled = isBaseWorn,
                            onClick = { onClearTreatments(activeBaseItemId) },
                            tag = "treatment_classic"
                        )
                        applicableTreatments.forEach { tr ->
                            val isOn = tr.id in activeTreatments
                            TreatmentPill(
                                label = tr.label,
                                isGeometry = tr.kind == TreatmentKind.GEOMETRY_CUTOUT,
                                selected = isOn,
                                enabled = isBaseWorn,
                                onClick = { onToggleTreatment(activeBaseItemId, tr.id) },
                                tag = "treatment_${tr.id}"
                            )
                        }
                    }
                }

                // Level 6: Wash / Colour Variants
                if (activeType.washes.isNotEmpty()) {
                    Text(
                        text = "Wash & Colour",
                        style = MaterialTheme.typography.labelMedium,
                        color = FindlytsColors.TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeType.washes.forEach { wash ->
                            val selected = activeColors?.primary?.equals(wash.primaryHex, ignoreCase = true) == true
                            Surface(
                                color = if (selected) FindlytsColors.CardHover else FindlytsColors.Canvas,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) FindlytsColors.StrokeActive else FindlytsColors.Stroke
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = 40.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(enabled = isBaseWorn) { onApplyWash(activeBaseItemId, wash) }
                                    .testTag("wash_${wash.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColorOrDefault(wash.primaryHex))
                                            .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                    )
                                    Text(
                                        text = wash.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!isBaseWorn) FindlytsColors.TextMuted
                                        else if (selected) FindlytsColors.TextPrimary
                                        else FindlytsColors.TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Level 7: Fit Selection (Tight / Normal / Loose — strictly separate from garment cut!)
                val fitSupported = activeType.supportsFit && (activeCut?.supportsFit != false)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Strings.t(lang, "fitTitle"),
                        style = MaterialTheme.typography.labelMedium,
                        color = FindlytsColors.TextSecondary
                    )
                    if (!fitSupported) {
                        Text(
                            text = "Fixed sizing",
                            style = MaterialTheme.typography.labelSmall,
                            color = FindlytsColors.TextMuted
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(FindlytsColors.Canvas)
                        .border(1.dp, FindlytsColors.Stroke, RoundedCornerShape(999.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    GarmentFitMode.entries.forEach { mode ->
                        val selected = activeFit == mode
                        val enabled = fitSupported && isBaseWorn
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    when {
                                        !enabled -> Color.Transparent
                                        selected -> FindlytsColors.Accent
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable(enabled = enabled) { onSetFitMode(activeBaseItemId, mode) }
                                .padding(horizontal = 6.dp, vertical = 5.dp)
                                .testTag("hier_fit_${mode.id}")
                        ) {
                            Text(
                                text = Strings.t(lang, mode.labelKey),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected && enabled) FontWeight.SemiBold else FontWeight.Medium,
                                color = when {
                                    !enabled -> FindlytsColors.TextMuted.copy(alpha = 0.55f)
                                    selected -> FindlytsColors.OnAccent
                                    else -> FindlytsColors.TextSecondary
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CutSilhouetteCard(
    cut: GarmentCutDef,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        color = if (isSelected) FindlytsColors.CardHover else FindlytsColors.Card,
        shape = shape,
        border = BorderStroke(
            width = if (isSelected) 1.4.dp else 1.dp,
            color = if (isSelected) FindlytsColors.StrokeActive else FindlytsColors.Stroke
        ),
        modifier = modifier
            .height(74.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("cut_card_${cut.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cut.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = FindlytsColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = FindlytsColors.Accent,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = cut.shortNote,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = FindlytsColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TreatmentPill(
    label: String,
    isGeometry: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        color = when {
            !enabled -> FindlytsColors.Card.copy(alpha = 0.55f)
            selected -> FindlytsColors.Accent
            else -> FindlytsColors.Canvas
        },
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                !enabled -> FindlytsColors.Stroke.copy(alpha = 0.45f)
                selected -> FindlytsColors.Accent
                else -> FindlytsColors.Stroke
            }
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            if (isGeometry) {
                Icon(
                    imageVector = Icons.Rounded.ContentCut,
                    contentDescription = "3D mesh cut",
                    tint = if (selected && enabled) FindlytsColors.OnAccent else FindlytsColors.TextSecondary,
                    modifier = Modifier.size(12.dp)
                )
            } else if (selected && enabled) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = FindlytsColors.OnAccent,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = when {
                    !enabled -> FindlytsColors.TextMuted.copy(alpha = 0.55f)
                    selected -> FindlytsColors.OnAccent
                    else -> FindlytsColors.TextSecondary
                },
                maxLines = 1
            )
        }
    }
}
