package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.character.TattooCatalog
import com.example.core.character.TattooMotif
import com.example.core.character.TattooSelection
import com.example.core.character.TattooZone
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.FindlytsColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TattoosSection(
    uiState: CharacterUiState,
    onSetTattoo: (TattooSelection) -> Unit,
    onRemoveTattoo: (TattooZone) -> Unit,
    onClearTattoos: () -> Unit,
    onFocusCameraPreset: (String) -> Unit
) {
    val lang = uiState.lang
    var selectedZone by remember { mutableStateOf(TattooZone.LEFT_ARM_SLEEVE) }
    val activeSelection = uiState.tattoos[selectedZone]
    val activeCount = uiState.tattoos.size

    StudioSectionCard(
        title = Strings.t(lang, "tat_title"),
        icon = Icons.Rounded.AutoFixHigh
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (activeCount > 0) {
                    "${Strings.t(lang, "tat_active")} · $activeCount"
                } else {
                    Strings.t(lang, "tat_subtitle")
                },
                style = MaterialTheme.typography.labelMedium,
                color = FindlytsColors.TextSecondary,
                modifier = Modifier.weight(1f)
            )
            if (activeCount > 0) {
                TextButton(
                    onClick = onClearTattoos,
                    modifier = Modifier.testTag("tattoos_clear_all_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = Strings.t(lang, "tat_clear_all"),
                        tint = FindlytsColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = Strings.t(lang, "tat_clear_all"),
                        color = FindlytsColors.TextSecondary,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        // Anatomical placement zones (multiple zones can be layered simultaneously)
        Text(
            text = Strings.t(lang, "tat_zone_label"),
            style = MaterialTheme.typography.labelMedium,
            color = FindlytsColors.TextSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            TattooZone.entries.forEach { zone ->
                val isSelected = selectedZone == zone
                val hasInk = uiState.tattoos.containsKey(zone)
                TouchPillChip(
                    label = if (hasInk) "${Strings.t(lang, zone.labelKey)} •" else Strings.t(lang, zone.labelKey),
                    selected = isSelected,
                    unselectedColor = if (hasInk) FindlytsColors.CardHover else FindlytsColors.Canvas,
                    onClick = {
                        selectedZone = zone
                        onFocusCameraPreset(zone.cameraPreset)
                    },
                    modifier = Modifier.testTag("tat_zone_${zone.id}")
                )
            }
        }

        // Motif picker (tapping None removes ink from the selected zone)
        Text(
            text = Strings.t(lang, "tat_motif_label"),
            style = MaterialTheme.typography.labelMedium,
            color = FindlytsColors.TextSecondary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TouchPillChip(
                label = Strings.t(lang, "tat_none"),
                selected = activeSelection == null,
                onClick = { onRemoveTattoo(selectedZone) },
                modifier = Modifier.testTag("tat_motif_none")
            )
            TattooMotif.entries.forEach { motif ->
                val selected = activeSelection?.motif == motif
                TouchPillChip(
                    label = Strings.t(lang, motif.labelKey),
                    selected = selected,
                    onClick = {
                        val base = activeSelection ?: TattooSelection(
                            zone = selectedZone,
                            motif = motif,
                            inkHex = TattooCatalog.DEFAULT_INK_HEX,
                            opacity = 0.82f,
                            scale = 1.0f
                        )
                        onSetTattoo(base.copy(zone = selectedZone, motif = motif))
                    },
                    modifier = Modifier.testTag("tat_motif_${motif.id}")
                )
            }
        }

        // Ink pigments + intensity/scale sliders when the active zone has a tattoo
        if (activeSelection != null) {
            Text(
                text = Strings.t(lang, "tat_ink_label"),
                style = MaterialTheme.typography.labelMedium,
                color = FindlytsColors.TextSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TattooCatalog.INKS.forEach { ink ->
                    val selected = activeSelection.inkHex.equals(ink.hex, ignoreCase = true)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                onSetTattoo(activeSelection.copy(inkHex = ink.hex))
                            }
                            .testTag("tat_ink_${ink.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (selected) 30.dp else 24.dp)
                                .clip(CircleShape)
                                .background(parseHexColorOrDefault(ink.hex))
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) FindlytsColors.Accent else FindlytsColors.Stroke,
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }

            StudioSliderRow(
                label = Strings.t(lang, "tat_opacity"),
                value = activeSelection.opacity,
                valueRange = 0.2f..1.0f,
                tag = "slider_tat_opacity",
                format = { "${(it * 100f).toInt()}%" },
                onValueChange = { onSetTattoo(activeSelection.copy(opacity = it)) }
            )

            StudioSliderRow(
                label = Strings.t(lang, "tat_scale"),
                value = activeSelection.scale,
                valueRange = 0.6f..1.6f,
                tag = "slider_tat_scale",
                format = { String.format(Locale.US, "%.2fx", it) },
                onValueChange = { onSetTattoo(activeSelection.copy(scale = it)) }
            )
        }
    }
}
