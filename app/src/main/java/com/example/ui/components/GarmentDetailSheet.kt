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
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.core.character.ClothingItem
import com.example.core.character.FabricMaterial
import com.example.core.character.FashionTaxonomy
import com.example.core.character.GarmentFitMode
import com.example.core.character.GarmentStyleSpec
import com.example.core.character.GarmentStyler
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.FindlytsColors
import com.example.ui.theme.LuxuryColors
import java.util.Locale

private val DETAIL_SWATCHES = listOf(
    "#14161D", "#F2F3F7", "#2E3545", "#8B8175",
    "#C8B8A2", "#3B4A3F", "#7F2A33", "#1F3B5C",
    "#D4A373", "#52525B"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GarmentDetailSheet(
    item: ClothingItem,
    uiState: CharacterUiState,
    onDismiss: () -> Unit,
    onWearItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onSetFitMode: (String, GarmentFitMode) -> Unit,
    onSetClothColor: (String, String?, String?) -> Unit,
    onSetMaterial: (String, FabricMaterial) -> Unit,
    onSetPattern: (String, String) -> Unit,
    onToggleSave: (String) -> Unit,
    onOpenColorPicker: (String, String, (String) -> Unit) -> Unit
) {
    val lang = uiState.lang
    val meta = remember(item.id) { FashionTaxonomy.metadataFor(item) }
    val isWorn = item.id in uiState.wornOutfit
    val isSaved = item.id in uiState.savedGarmentIds
    val currentFit = uiState.garmentFits[item.id] ?: GarmentFitMode.DEFAULT
    val currentMaterial = uiState.garmentMaterials[item.id] ?: meta.defaultMaterial
    val activeColors = uiState.clothColors[item.id] ?: item.colors
    val activeStyle = uiState.clothStyles[item.id] ?: item.style ?: GarmentStyleSpec()
    val itemName = item.label[lang] ?: item.label["en"] ?: item.id
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FindlytsColors.Surface,
        contentColor = FindlytsColors.TextPrimary,
        scrimColor = Color(0x66000000),
        modifier = Modifier.testTag("garment_detail_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: Name, subtype, bookmark & close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = itemName,
                        style = MaterialTheme.typography.titleLarge,
                        color = FindlytsColors.TextPrimary
                    )
                    Text(
                        text = "${meta.subtype} · ${Strings.t(lang, "originalCutLabel")}: ${meta.originalCut}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FindlytsColors.TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = { onToggleSave(item.id) },
                        modifier = Modifier.testTag("detail_save_garment_btn")
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = Strings.t(lang, "savedPiecesFilter"),
                            tint = if (isSaved) FindlytsColors.TextPrimary else FindlytsColors.TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("detail_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = Strings.t(lang, "close"),
                            tint = FindlytsColors.TextSecondary
                        )
                    }
                }
            }

            // Compatibility status + style tags
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = FindlytsColors.Positive,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = Strings.t(lang, "compatibleLabel"),
                    style = MaterialTheme.typography.labelMedium,
                    color = FindlytsColors.Positive
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                meta.styles.take(5).forEach { st ->
                    val isHot = st.id == "hot"
                    Surface(
                        color = if (isHot) FindlytsColors.HotTag.copy(alpha = 0.16f) else FindlytsColors.CardHover,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isHot) FindlytsColors.HotTag.copy(alpha = 0.45f) else FindlytsColors.Stroke
                        )
                    ) {
                        Text(
                            text = st.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isHot) FindlytsColors.HotTag else FindlytsColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                meta.lengthLabel?.let { lbl ->
                    AttributeChip(lbl)
                }
                meta.necklineLabel?.let { lbl ->
                    AttributeChip(lbl)
                }
                meta.sleeveLabel?.let { lbl ->
                    AttributeChip(lbl)
                }
                meta.waistLabel?.let { lbl ->
                    AttributeChip(lbl)
                }
                meta.legLabel?.let { lbl ->
                    AttributeChip(lbl)
                }
            }

            // MANDATORY SHARED FEATURE: Tight | Normal | Loose fit selector
            StudioSectionCard(title = Strings.t(lang, "fitTitle")) {
                if (meta.supportsFit) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp))
                            .background(FindlytsColors.Canvas)
                            .border(1.dp, FindlytsColors.Stroke, RoundedCornerShape(999.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        GarmentFitMode.entries.forEach { mode ->
                            val selected = currentFit == mode
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) FindlytsColors.Accent else Color.Transparent)
                                    .clickable {
                                        if (!isWorn) onWearItem(item.id)
                                        onSetFitMode(item.id, mode)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                                    .testTag("fit_mode_${mode.id}")
                            ) {
                                Text(
                                    text = Strings.t(lang, mode.labelKey),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) FindlytsColors.OnAccent else FindlytsColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Text(
                        text = "${Strings.t(lang, "originalCutLabel")}: ${meta.originalCut}  ·  ${Strings.t(lang, "fitTitle")}: ${Strings.t(lang, currentFit.labelKey)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FindlytsColors.TextSecondary
                    )
                } else {
                    Text(
                        text = Strings.t(lang, "fitUnsupported"),
                        style = MaterialTheme.typography.bodySmall,
                        color = FindlytsColors.TextMuted
                    )
                }
            }

            // Colour customisation
            StudioSectionCard(title = Strings.t(lang, "colourTitle")) {
                val swatches = remember(item.id) {
                    buildList {
                        add(item.colors.primary.lowercase(Locale.US))
                        addAll(DETAIL_SWATCHES.map { it.lowercase(Locale.US) })
                    }.distinct()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    swatches.forEach { hex ->
                        val active = activeColors.primary.equals(hex, ignoreCase = true)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onSetClothColor(item.id, hex, null) }
                                .testTag("detail_swatch_${hex.removePrefix("#")}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (active) 36.dp else 30.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColorOrDefault(hex))
                                    .border(
                                        width = if (active) 2.dp else 1.dp,
                                        color = if (active) FindlytsColors.Accent else FindlytsColors.Stroke,
                                        shape = CircleShape
                                    )
                            )
                        }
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
                            .testTag("detail_custom_color")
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

            // Material selector (backed by real ClothSolver fabric physics presets)
            if (meta.supportedMaterials.size > 1) {
                StudioSectionCard(title = Strings.t(lang, "materialLabel")) {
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
                                onClick = {
                                    if (!isWorn) onWearItem(item.id)
                                    onSetMaterial(item.id, mat)
                                },
                                modifier = Modifier.testTag("detail_material_${mat.id}")
                            )
                        }
                    }
                }
            }

            // Pattern selector (for compatible garments)
            if (meta.supportsFit) {
                StudioSectionCard(title = Strings.t(lang, "patternLabel")) {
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
                                onClick = {
                                    if (!isWorn) onWearItem(item.id)
                                    onSetPattern(item.id, patId)
                                },
                                modifier = Modifier.testTag("detail_pattern_$patId")
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = FindlytsColors.Stroke)

            // Primary action: Add to Look / Remove from Look
            if (isWorn) {
                OutlinedButton(
                    onClick = {
                        onRemoveItem(item.id)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, FindlytsColors.Stroke),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("detail_remove_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = FindlytsColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = Strings.t(lang, "removeFromLookBtn"),
                        color = FindlytsColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Button(
                    onClick = { onWearItem(item.id) },
                    enabled = uiState.isReady && !uiState.isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FindlytsColors.Accent,
                        contentColor = FindlytsColors.OnAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("detail_add_btn")
                ) {
                    Text(
                        text = Strings.t(lang, "addToLookBtn"),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun AttributeChip(text: String) {
    Surface(
        color = FindlytsColors.Card,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, FindlytsColors.Stroke)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = FindlytsColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}
