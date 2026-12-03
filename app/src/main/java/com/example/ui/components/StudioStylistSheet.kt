package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import com.example.core.character.GarmentStyleSpec
import com.example.core.simulation.GarmentPhysicsSpec
import com.example.ui.CharacterUiState
import com.example.ui.CuratedLook
import com.example.ui.CuratedWardrobeCatalog
import com.example.ui.LookOccasion
import com.example.ui.Strings
import com.example.ui.theme.LuxuryColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudioStylistSheet(
    uiState: CharacterUiState,
    onDismiss: () -> Unit,
    onApplyCuratedLook: (CuratedLook) -> Unit,
    onFocusGarment: (String) -> Unit,
    onWearItem: (String) -> Unit,
    onSetUnderwear: (Boolean) -> Unit,
    onSetClothEnabled: (Boolean) -> Unit,
    onSetWindStrength: (Float) -> Unit,
    onSetShirtStyle: (String, GarmentStyleSpec) -> Unit,
    onApplyCutPreset: (String, String) -> Unit,
    onSetGarmentPhysics: (String, GarmentPhysicsSpec) -> Unit,
    onReleaseAllPins: (String?) -> Unit,
    onRestorePins: (String?) -> Unit,
    onRelaxCloth: (String?) -> Unit,
    onResetClothDrape: () -> Unit
) {
    val lang = uiState.lang
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LuxuryColors.Obsidian,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("studio_stylist_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Strings.t(lang, "studioSheetTitle"),
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = Strings.t(lang, "studioSheetSubtitle"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(LuxuryColors.CardElevated)
                        .testTag("close_stylist_sheet_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = Strings.t(lang, "close"),
                        tint = Color.White
                    )
                }
            }

            // Curated Built-In Wardrobe Looks Card
            Surface(
                color = LuxuryColors.CardBg,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .border(1.dp, LuxuryColors.HairlineBorder, MaterialTheme.shapes.medium)
                    .testTag("curated_looks_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(LuxuryColors.VioletStart, LuxuryColors.VioletEnd)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Style,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Column {
                            Text(
                                text = Strings.t(lang, "curatedLooksTitle"),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = Strings.t(lang, "curatedLooksHint"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    var occasionFilter by remember { mutableStateOf(LookOccasion.ALL.id) }
                    val visibleLooks = remember(occasionFilter) {
                        CuratedWardrobeCatalog.looksForOccasion(occasionFilter)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        for (occ in LookOccasion.entries) {
                            val active = occasionFilter == occ.id
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (active) LuxuryColors.VioletStart else LuxuryColors.CardElevated)
                                    .border(
                                        1.dp,
                                        if (active) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { occasionFilter = occ.id }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("sheet_occ_${occ.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = Strings.t(lang, occ.labelKey),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        for (look in visibleLooks) {
                            val selected = uiState.activeLookId == look.id
                            val accent = parseHexColorOrDefault(look.accentHex, LuxuryColors.VioletBright)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) LuxuryColors.VioletStart.copy(alpha = 0.25f)
                                        else LuxuryColors.CardElevated
                                    )
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = uiState.isReady && !uiState.isBusy) {
                                        onApplyCuratedLook(look)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("curated_look_${look.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = Strings.t(lang, look.labelKey),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = LuxuryColors.VioletBright,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // CLO Garment & Physics Studio (Universal across all garments)
            CloGarmentStudioCard(
                uiState = uiState,
                onFocusGarment = onFocusGarment,
                onWearItem = onWearItem,
                onSetShirtStyle = onSetShirtStyle,
                onApplyCutPreset = onApplyCutPreset,
                onSetGarmentPhysics = onSetGarmentPhysics,
                onReleaseAllPins = onReleaseAllPins,
                onRestorePins = onRestorePins,
                onRelaxCloth = onRelaxCloth,
                onResetClothDrape = onResetClothDrape
            )

            // Global Cloth Physics & Underwear Settings
            Surface(
                color = LuxuryColors.CardBg,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.border(1.dp, LuxuryColors.HairlineBorder, MaterialTheme.shapes.medium)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = LuxuryColors.CoolMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = Strings.t(lang, "cloth"),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }

                    SheetSwitchRow(
                        label = Strings.t(lang, "underwearToggle"),
                        checked = uiState.underwearEnabled,
                        tag = "switch_underwear",
                        onCheckedChange = onSetUnderwear
                    )
                    SheetSwitchRow(
                        label = Strings.t(lang, "cloth"),
                        checked = uiState.clothEnabled,
                        tag = "switch_cloth_physics",
                        onCheckedChange = onSetClothEnabled
                    )
                    CloSliderRow(
                        label = Strings.t(lang, "wind"),
                        value = uiState.windStrength,
                        valueRange = 0f..1f,
                        tag = "slider_wind",
                        format = { String.format(Locale.US, "%.2f", it) },
                        onValueChange = onSetWindStrength
                    )
                }
            }

            if (uiState.clothStats.isNotEmpty()) {
                Surface(
                    color = LuxuryColors.CardElevated,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.border(1.dp, LuxuryColors.HairlineBorder, MaterialTheme.shapes.small)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        for (st in uiState.clothStats) {
                            val pen = st.penetrationMm?.let { String.format(Locale.US, " · pen %.1fmm", it) } ?: ""
                            Text(
                                text = "${st.id}: ${st.freeParticles}/${st.particles}p · ${st.steps} steps$pen",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetSwitchRow(
    label: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = LuxuryColors.VioletStart
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}

