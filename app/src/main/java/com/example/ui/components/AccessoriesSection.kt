package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.character.AccessoryCatalog
import com.example.core.character.AccessoryCatalogItem
import com.example.core.character.AccessorySelection
import com.example.core.character.AccessorySlot
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.FindlytsColors
import com.example.ui.theme.MonoFont
import java.util.Locale

@Composable
fun AccessoriesSection(
    uiState: CharacterUiState,
    onSetAccessory: (AccessorySelection) -> Unit,
    onRemoveAccessory: (AccessorySlot) -> Unit,
    onClearAllAccessories: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = uiState.lang
    var activeSlot by remember { mutableStateOf(AccessorySlot.EYEWEAR) }
    val slotItems = remember(activeSlot) { AccessoryCatalog.itemsForSlot(activeSlot) }
    val activeSelection = uiState.accessories[activeSlot]
    val activeCount = uiState.accessories.size

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + clear all shortcut
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (activeCount > 0) "${Strings.t(lang, "cat_accessories")} · ${Strings.t(lang, "acc_active_count")} $activeCount"
                else Strings.t(lang, "cat_accessories"),
                style = MaterialTheme.typography.titleSmall,
                color = FindlytsColors.TextPrimary
            )
            if (activeCount > 0) {
                TextButton(
                    onClick = onClearAllAccessories,
                    modifier = Modifier.testTag("accessories_clear_all")
                ) {
                    Text(Strings.t(lang, "acc_clear_all"), color = FindlytsColors.TextSecondary)
                }
            }
        }

        // Slot switcher pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AccessorySlot.entries.forEach { slot ->
                val hasEquipped = slot in uiState.accessories
                TouchPillChip(
                    label = if (hasEquipped) "${Strings.t(lang, slot.labelKey)} •" else Strings.t(lang, slot.labelKey),
                    selected = slot == activeSlot,
                    onClick = { activeSlot = slot },
                    modifier = Modifier.testTag("acc_slot_${slot.id}")
                )
            }
        }

        // Slot item cards (None + 3 real 3D accessories per slot)
        val cards: List<AccessoryCatalogItem?> = listOf(null) + slotItems
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("accessories_grid")
        ) {
            cards.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { item ->
                        if (item == null) {
                            AccessoryNoneCard(
                                label = Strings.t(lang, "acc_none"),
                                isSelected = activeSelection == null,
                                onClick = { onRemoveAccessory(activeSlot) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            val isSelected = activeSelection?.itemId == item.id
                            val swatchHex = if (isSelected && activeSelection != null) {
                                activeSelection.colorHex
                            } else {
                                item.defaultColor
                            }
                            AccessoryItemCard(
                                item = item,
                                swatchHex = swatchHex,
                                isSelected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        onRemoveAccessory(activeSlot)
                                    } else {
                                        onSetAccessory(AccessoryCatalog.defaultSelectionFor(item))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (pair.size < 2) Spacer(Modifier.weight(1f))
                }
            }
        }

        // Active item finish + micro-fit sliders
        if (activeSelection != null) {
            val activeItem = remember(activeSelection.itemId) {
                AccessoryCatalog.itemById(activeSelection.itemId)
            }
            if (activeItem != null) {
                StudioSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeItem.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = FindlytsColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeItem.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = FindlytsColors.TextSecondary,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = activeSelection.colorHex.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFont,
                            color = FindlytsColors.TextSecondary
                        )
                    }

                    // Finish / Colour swatches (48dp touch targets)
                    Text(
                        text = Strings.t(lang, "acc_finish"),
                        style = MaterialTheme.typography.labelMedium,
                        color = FindlytsColors.TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        AccessoryCatalog.FINISH_PALETTE.forEach { fin ->
                            val isChosen = activeSelection.colorHex.equals(fin.hex, ignoreCase = true)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        onSetAccessory(activeSelection.copy(colorHex = fin.hex))
                                    }
                                    .testTag("acc_finish_${fin.id}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(if (isChosen) 32.dp else 26.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColorOrDefault(fin.hex))
                                        .border(
                                            width = if (isChosen) 2.dp else 1.dp,
                                            color = if (isChosen) FindlytsColors.Accent else FindlytsColors.Stroke,
                                            shape = CircleShape
                                        )
                                ) {
                                    if (isChosen) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = fin.label,
                                            tint = if (fin.hex.equals("#ECE9E2", true) || fin.hex.equals("#D4D8E0", true)) {
                                                Color(0xFF0B0D12)
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Position micro-offset slider
                    AccessoryMicroSlider(
                        label = Strings.t(lang, "acc_height"),
                        valueText = String.format(Locale.US, "%+.0f mm", activeSelection.yOffset * 1000f),
                        value = activeSelection.yOffset,
                        range = -0.05f..0.05f,
                        onValueChange = { nextY ->
                            onSetAccessory(activeSelection.copy(yOffset = nextY))
                        },
                        tag = "acc_offset_slider"
                    )

                    // Scale micro-offset slider
                    AccessoryMicroSlider(
                        label = Strings.t(lang, "acc_scale"),
                        valueText = "${(activeSelection.scale * 100f).toInt()}%",
                        value = activeSelection.scale,
                        range = 0.82f..1.20f,
                        onValueChange = { nextS ->
                            onSetAccessory(activeSelection.copy(scale = nextS))
                        },
                        tag = "acc_scale_slider"
                    )
                }
            }
        }
    }
}

@Composable
private fun AccessoryNoneCard(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        color = if (isSelected) FindlytsColors.CardHover else FindlytsColors.Card,
        shape = shape,
        border = BorderStroke(
            width = if (isSelected) 1.4.dp else 1.dp,
            color = if (isSelected) FindlytsColors.StrokeActive else FindlytsColors.Stroke
        ),
        modifier = modifier
            .height(92.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("acc_item_none")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Block,
                contentDescription = label,
                tint = if (isSelected) FindlytsColors.Accent else FindlytsColors.TextMuted,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isSelected) FindlytsColors.TextPrimary else FindlytsColors.TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AccessoryItemCard(
    item: AccessoryCatalogItem,
    swatchHex: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        color = if (isSelected) FindlytsColors.CardHover else FindlytsColors.Card,
        shape = shape,
        border = BorderStroke(
            width = if (isSelected) 1.4.dp else 1.dp,
            color = if (isSelected) FindlytsColors.StrokeActive else FindlytsColors.Stroke
        ),
        modifier = modifier
            .height(92.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("acc_item_${item.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(parseHexColorOrDefault(swatchHex))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                )
                if (isSelected) {
                    Text(
                        text = "ON",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = FindlytsColors.Accent
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = FindlytsColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = FindlytsColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AccessoryMicroSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    tag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = FindlytsColors.TextSecondary
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFont,
                color = FindlytsColors.TextPrimary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = FindlytsColors.Accent,
                activeTrackColor = FindlytsColors.Accent,
                inactiveTrackColor = FindlytsColors.Stroke
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        )
    }
}
