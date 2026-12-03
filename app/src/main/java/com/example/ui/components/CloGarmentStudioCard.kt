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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.South
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.core.character.ClothingItem
import com.example.core.character.GarmentStyleSpec
import com.example.core.character.GarmentStyler
import com.example.core.simulation.ClothFabricPresets
import com.example.core.simulation.ClothPinSynthesizer
import com.example.core.simulation.GarmentPhysicsSpec
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.LuxuryColors
import com.example.ui.theme.MonoFont
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloGarmentStudioCard(
    uiState: CharacterUiState,
    onFocusGarment: (String) -> Unit,
    onWearItem: (String) -> Unit,
    onSetShirtStyle: (String, GarmentStyleSpec) -> Unit,
    onApplyCutPreset: (String, String) -> Unit,
    onSetGarmentPhysics: (String, GarmentPhysicsSpec) -> Unit,
    onReleaseAllPins: (String?) -> Unit,
    onRestorePins: (String?) -> Unit,
    onRelaxCloth: (String?) -> Unit,
    onResetClothDrape: () -> Unit
) {
    val lang = uiState.lang
    val catalog = uiState.clothingCatalog
    val wornSet = uiState.wornOutfit.toSet()

    val eligibleWornItems: List<ClothingItem> = remember(catalog, uiState.wornOutfit) {
        val byId = catalog?.items?.associateBy { it.id }.orEmpty()
        uiState.wornOutfit.mapNotNull { id -> byId[id] }
            .filter { ClothPinSynthesizer.isClothEligible(it.slot) }
            .sortedWith(
                compareBy<ClothingItem> {
                    if (it.slot == "underwear" || it.slot == "bra") 1 else 0
                }.thenByDescending { it.layer }
            )
    }

    val activeItem = remember(eligibleWornItems, uiState.focusedGarmentId) {
        eligibleWornItems.firstOrNull { it.id == uiState.focusedGarmentId }
            ?: eligibleWornItems.firstOrNull()
    }

    Surface(
        color = LuxuryColors.CardBg,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .border(1.dp, LuxuryColors.HairlineBorder, MaterialTheme.shapes.medium)
            .testTag("shirt_studio_card")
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
                Icon(
                    imageVector = Icons.Rounded.Checkroom,
                    contentDescription = null,
                    tint = LuxuryColors.VioletBright,
                    modifier = Modifier.size(20.dp)
                )
                val activeLabel = activeItem?.let {
                    it.label[lang] ?: it.label["en"] ?: it.id
                }
                Text(
                    text = if (activeLabel != null) {
                        "${Strings.t(lang, "cloEngineTitle")} · $activeLabel"
                    } else {
                        Strings.t(lang, "cloEngineTitle")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (activeItem == null) {
                Text(
                    text = Strings.t(lang, "cloPutOnGarment"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = { onWearItem("tshirt") },
                    enabled = uiState.isReady,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("put_on_tshirt_btn")
                ) {
                    Text(Strings.t(lang, "putOnTshirt"))
                }
            } else {
                val targetId = activeItem.id

                // Target garment switcher across all currently worn cloth pieces
                if (eligibleWornItems.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (item in eligibleWornItems) {
                            val selected = item.id == targetId
                            val itemLabel = item.label[lang] ?: item.label["en"] ?: item.id
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (selected) LuxuryColors.VioletStart else LuxuryColors.CardElevated
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { onFocusGarment(item.id) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                    .testTag("target_garment_${item.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = itemLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Live CLO Pin & Drape Action Bar
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StudioActionChip(
                        icon = Icons.Rounded.South,
                        label = Strings.t(lang, "dropGarmentBtn"),
                        accent = LuxuryColors.VioletBright,
                        tag = "studio_drop_btn",
                        enabled = uiState.isReady && uiState.clothEnabled
                    ) { onReleaseAllPins(targetId) }

                    StudioActionChip(
                        icon = Icons.Rounded.PushPin,
                        label = Strings.t(lang, "repinGarmentBtn"),
                        accent = LuxuryColors.CoolMint,
                        tag = "studio_repin_btn",
                        enabled = uiState.isReady
                    ) { onRestorePins(targetId) }

                    StudioActionChip(
                        icon = Icons.Rounded.Air,
                        label = Strings.t(lang, "steamClothBtn"),
                        accent = LuxuryColors.CoolMint,
                        tag = "studio_steam_btn",
                        enabled = uiState.isReady && uiState.clothEnabled
                    ) { onRelaxCloth(targetId) }

                    StudioActionChip(
                        icon = Icons.Rounded.RestartAlt,
                        label = Strings.t(lang, "resetDrapeBtn"),
                        accent = Color.White,
                        tag = "studio_reset_drape_btn",
                        enabled = uiState.isReady
                    ) { onResetClothDrape() }
                }

                HorizontalDivider(color = LuxuryColors.HairlineBorder)

                // Fabric Material Presets + Live Physics Tuning
                val physSpec = uiState.clothPhysics[targetId] ?: GarmentPhysicsSpec()
                val effectiveMat = ClothFabricPresets.effectiveMaterial(targetId, activeItem.slot, physSpec)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Strings.t(lang, "fabricPreset"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!physSpec.isDefault()) {
                        TextButton(
                            onClick = { onSetGarmentPhysics(targetId, GarmentPhysicsSpec()) },
                            modifier = Modifier.testTag("reset_fabric_physics_btn")
                        ) {
                            Text(
                                text = Strings.t(lang, "physResetMat"),
                                style = MaterialTheme.typography.labelSmall,
                                color = LuxuryColors.VioletBright
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (presetId in ClothFabricPresets.PRESET_IDS) {
                        FilterChip(
                            selected = physSpec.fabricPreset == presetId,
                            onClick = {
                                onSetGarmentPhysics(targetId, physSpec.copy(fabricPreset = presetId))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = LuxuryColors.CardElevated,
                                selectedContainerColor = LuxuryColors.VioletStart,
                                selectedLabelColor = Color.White
                            ),
                            label = {
                                Text(
                                    text = Strings.t(lang, "fab_$presetId"),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("fabric_$presetId")
                        )
                    }
                }

                CloSliderRow(
                    label = Strings.t(lang, "physGravity"),
                    value = physSpec.gravityScale,
                    valueRange = 0f..2.2f,
                    tag = "slider_phys_gravity",
                    format = { String.format(Locale.US, "%.2fx", it) }
                ) { v ->
                    onSetGarmentPhysics(targetId, physSpec.copy(gravityScale = v))
                }

                CloSliderRow(
                    label = Strings.t(lang, "physShrinkage"),
                    value = physSpec.shrinkage,
                    valueRange = 0.86f..1.18f,
                    tag = "slider_phys_shrinkage",
                    format = { String.format(Locale.US, "%d%%", (it * 100f).toInt()) }
                ) { v ->
                    onSetGarmentPhysics(targetId, physSpec.copy(shrinkage = v))
                }

                CloSliderRow(
                    label = Strings.t(lang, "physPressure"),
                    value = physSpec.pressure,
                    valueRange = -0.6f..1.5f,
                    tag = "slider_phys_pressure"
                ) { v ->
                    onSetGarmentPhysics(targetId, physSpec.copy(pressure = v))
                }

                val effStretch = if (physSpec.stretchStiffness >= 0f) physSpec.stretchStiffness else effectiveMat.stretch
                CloSliderRow(
                    label = Strings.t(lang, "physStretch"),
                    value = effStretch,
                    valueRange = 0.15f..1.0f,
                    tag = "slider_phys_stretch",
                    format = { String.format(Locale.US, "%.2f", it) }
                ) { v ->
                    onSetGarmentPhysics(targetId, physSpec.copy(stretchStiffness = v))
                }

                val effBend = if (physSpec.bendStiffness >= 0f) physSpec.bendStiffness else effectiveMat.bend
                CloSliderRow(
                    label = Strings.t(lang, "physBend"),
                    value = effBend,
                    valueRange = 0.02f..0.95f,
                    tag = "slider_phys_bend",
                    format = { String.format(Locale.US, "%.2f", it) }
                ) { v ->
                    onSetGarmentPhysics(targetId, physSpec.copy(bendStiffness = v))
                }

                val effFriction = if (physSpec.friction >= 0f) physSpec.friction else effectiveMat.friction
                CloSliderRow(
                    label = Strings.t(lang, "physFriction"),
                    value = effFriction,
                    valueRange = 0f..0.95f,
                    tag = "slider_phys_friction",
                    format = { String.format(Locale.US, "%.2f", it) }
                ) { v ->
                    onSetGarmentPhysics(targetId, physSpec.copy(friction = v))
                }

                CloSliderRow(
                    label = Strings.t(lang, "physWindScale"),
                    value = physSpec.windMultiplier,
                    valueRange = 0f..2.2f,
                    tag = "slider_phys_wind",
                    format = { String.format(Locale.US, "%.2fx", it) }
                ) { v ->
                    onSetGarmentPhysics(targetId, physSpec.copy(windMultiplier = v))
                }

                HorizontalDivider(color = LuxuryColors.HairlineBorder)

                // Pattern & Cut Tailoring (Universal fit/hem/flare + upper-body cuts + patterns)
                val currentSpec = uiState.clothStyles[targetId] ?: activeItem.style ?: GarmentStyleSpec()

                if (activeItem.slot == "top") {
                    Text(
                        text = Strings.t(lang, "shirtCut"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (cut in GarmentStyler.SHIRT_CUTS) {
                            FilterChip(
                                selected = currentSpec.cut == cut,
                                onClick = { onApplyCutPreset(targetId, cut) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = LuxuryColors.CardElevated,
                                    selectedContainerColor = LuxuryColors.VioletStart,
                                    selectedLabelColor = Color.White
                                ),
                                label = {
                                    Text(
                                        text = Strings.t(lang, "cut_$cut"),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("cut_$cut")
                            )
                        }
                    }
                    HorizontalDivider(color = LuxuryColors.HairlineBorder)
                }

                Text(
                    text = Strings.t(lang, "pattern"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (pat in GarmentStyler.PATTERN_IDS) {
                        FilterChip(
                            selected = currentSpec.pattern == pat,
                            onClick = { onSetShirtStyle(targetId, currentSpec.copy(pattern = pat)) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = LuxuryColors.CardElevated,
                                selectedContainerColor = LuxuryColors.VioletStart,
                                selectedLabelColor = Color.White
                            ),
                            label = {
                                Text(
                                    text = Strings.t(lang, "pat_$pat"),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("pattern_$pat")
                        )
                    }
                }

                CloSliderRow(
                    label = Strings.t(lang, "hemFlare"),
                    value = currentSpec.hemFlare,
                    valueRange = -0.25f..0.65f,
                    tag = "slider_hem_flare"
                ) { v ->
                    onSetShirtStyle(targetId, currentSpec.copy(hemFlare = v))
                }

                CloSliderRow(
                    label = Strings.t(lang, "fitEase"),
                    value = currentSpec.fitEase,
                    valueRange = -0.08f..0.40f,
                    tag = "slider_shirt_ease"
                ) { v ->
                    onSetShirtStyle(targetId, currentSpec.copy(fitEase = v))
                }

                CloSliderRow(
                    label = Strings.t(lang, "hemLength"),
                    value = currentSpec.hemLength,
                    valueRange = -0.45f..0.30f,
                    tag = "slider_shirt_hem"
                ) { v ->
                    onSetShirtStyle(targetId, currentSpec.copy(hemLength = v))
                }

                if (activeItem.slot == "top") {
                    CloSliderRow(
                        label = Strings.t(lang, "sleeveLength"),
                        value = currentSpec.sleeveLength,
                        valueRange = -1f..1f,
                        tag = "slider_shirt_sleeve"
                    ) { v ->
                        onSetShirtStyle(targetId, currentSpec.copy(sleeveLength = v))
                    }
                    CloSliderRow(
                        label = Strings.t(lang, "necklineDepth"),
                        value = currentSpec.necklineDepth,
                        valueRange = 0f..1f,
                        tag = "slider_shirt_neck"
                    ) { v ->
                        onSetShirtStyle(targetId, currentSpec.copy(necklineDepth = v))
                    }
                }

                if (currentSpec.pattern != "solid") {
                    CloSliderRow(
                        label = Strings.t(lang, "patternScale"),
                        value = currentSpec.patternScale,
                        valueRange = 4f..32f,
                        format = { String.format(Locale.US, "%.0f", it) },
                        tag = "slider_pattern_scale"
                    ) { v ->
                        onSetShirtStyle(targetId, currentSpec.copy(patternScale = v))
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(LuxuryColors.CardElevated)
            .border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun CloSliderRow(
    label: String,
    value: Float,
    tag: String,
    valueRange: ClosedFloatingPointRange<Float> = -1f..1f,
    format: (Float) -> String = { String.format(Locale.US, "%+.2f", it) },
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = format(value),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFont,
                color = LuxuryColors.VioletBright
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = LuxuryColors.VioletStart,
                inactiveTrackColor = LuxuryColors.HairlineBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        )
    }
}
