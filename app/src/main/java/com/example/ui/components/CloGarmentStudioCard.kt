package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.South
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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

    val activeLabel = activeItem?.let { it.label[lang] ?: it.label["en"] ?: it.id }
    val cardTitle = if (activeLabel != null) {
        "${Strings.t(lang, "cloEngineTitle")} · $activeLabel"
    } else {
        Strings.t(lang, "cloEngineTitle")
    }

    StudioSectionCard(
        title = cardTitle,
        icon = Icons.Rounded.Checkroom,
        iconTint = LuxuryColors.VioletBright,
        modifier = Modifier.testTag("shirt_studio_card")
    ) {
        if (activeItem == null) {
            Text(
                text = Strings.t(lang, "cloPutOnGarment"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(
                onClick = { onWearItem("tshirt") },
                enabled = uiState.isReady,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = LuxuryColors.VioletStart,
                    contentColor = LuxuryColors.OnAccent
                ),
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
                        val itemLabel = item.label[lang] ?: item.label["en"] ?: item.id
                        TouchPillChip(
                            label = itemLabel,
                            selected = item.id == targetId,
                            onClick = { onFocusGarment(item.id) },
                            modifier = Modifier.testTag("target_garment_${item.id}")
                        )
                    }
                }
            }

            // Live CLO Pin & Drape Action Bar (48dp touch targets)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TouchPillChip(
                    label = Strings.t(lang, "dropGarmentBtn"),
                    icon = Icons.Rounded.South,
                    selected = false,
                    enabled = uiState.isReady && uiState.clothEnabled,
                    unselectedColor = LuxuryColors.Obsidian.copy(alpha = 0.65f),
                    onClick = { onReleaseAllPins(targetId) },
                    modifier = Modifier.testTag("studio_drop_btn")
                )
                TouchPillChip(
                    label = Strings.t(lang, "repinGarmentBtn"),
                    icon = Icons.Rounded.PushPin,
                    selected = false,
                    enabled = uiState.isReady,
                    unselectedColor = LuxuryColors.Obsidian.copy(alpha = 0.65f),
                    onClick = { onRestorePins(targetId) },
                    modifier = Modifier.testTag("studio_repin_btn")
                )
                TouchPillChip(
                    label = Strings.t(lang, "steamClothBtn"),
                    icon = Icons.Rounded.Air,
                    selected = false,
                    enabled = uiState.isReady && uiState.clothEnabled,
                    unselectedColor = LuxuryColors.Obsidian.copy(alpha = 0.65f),
                    onClick = { onRelaxCloth(targetId) },
                    modifier = Modifier.testTag("studio_steam_btn")
                )
                TouchPillChip(
                    label = Strings.t(lang, "resetDrapeBtn"),
                    icon = Icons.Rounded.RestartAlt,
                    selected = false,
                    enabled = uiState.isReady,
                    unselectedColor = LuxuryColors.Obsidian.copy(alpha = 0.65f),
                    onClick = onResetClothDrape,
                    modifier = Modifier.testTag("studio_reset_drape_btn")
                )
            }

            HorizontalDivider(color = LuxuryColors.SubtleDivider)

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
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("reset_fabric_physics_btn")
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
                    TouchPillChip(
                        label = Strings.t(lang, "fab_$presetId"),
                        selected = physSpec.fabricPreset == presetId,
                        onClick = {
                            onSetGarmentPhysics(targetId, physSpec.copy(fabricPreset = presetId))
                        },
                        modifier = Modifier.testTag("fabric_$presetId")
                    )
                }
            }

            StudioSliderRow(
                label = Strings.t(lang, "physGravity"),
                value = physSpec.gravityScale,
                valueRange = 0f..2.2f,
                tag = "slider_phys_gravity",
                format = { String.format(Locale.US, "%.2fx", it) }
            ) { v ->
                onSetGarmentPhysics(targetId, physSpec.copy(gravityScale = v))
            }

            StudioSliderRow(
                label = Strings.t(lang, "physShrinkage"),
                value = physSpec.shrinkage,
                valueRange = 0.86f..1.18f,
                tag = "slider_phys_shrinkage",
                format = { String.format(Locale.US, "%d%%", (it * 100f).toInt()) }
            ) { v ->
                onSetGarmentPhysics(targetId, physSpec.copy(shrinkage = v))
            }

            StudioSliderRow(
                label = Strings.t(lang, "physPressure"),
                value = physSpec.pressure,
                valueRange = -0.6f..1.5f,
                tag = "slider_phys_pressure"
            ) { v ->
                onSetGarmentPhysics(targetId, physSpec.copy(pressure = v))
            }

            val effStretch = if (physSpec.stretchStiffness >= 0f) physSpec.stretchStiffness else effectiveMat.stretch
            StudioSliderRow(
                label = Strings.t(lang, "physStretch"),
                value = effStretch,
                valueRange = 0.15f..1.0f,
                tag = "slider_phys_stretch",
                format = { String.format(Locale.US, "%.2f", it) }
            ) { v ->
                onSetGarmentPhysics(targetId, physSpec.copy(stretchStiffness = v))
            }

            val effBend = if (physSpec.bendStiffness >= 0f) physSpec.bendStiffness else effectiveMat.bend
            StudioSliderRow(
                label = Strings.t(lang, "physBend"),
                value = effBend,
                valueRange = 0.02f..0.95f,
                tag = "slider_phys_bend",
                format = { String.format(Locale.US, "%.2f", it) }
            ) { v ->
                onSetGarmentPhysics(targetId, physSpec.copy(bendStiffness = v))
            }

            val effFriction = if (physSpec.friction >= 0f) physSpec.friction else effectiveMat.friction
            StudioSliderRow(
                label = Strings.t(lang, "physFriction"),
                value = effFriction,
                valueRange = 0f..0.95f,
                tag = "slider_phys_friction",
                format = { String.format(Locale.US, "%.2f", it) }
            ) { v ->
                onSetGarmentPhysics(targetId, physSpec.copy(friction = v))
            }

            StudioSliderRow(
                label = Strings.t(lang, "physWindScale"),
                value = physSpec.windMultiplier,
                valueRange = 0f..2.2f,
                tag = "slider_phys_wind",
                format = { String.format(Locale.US, "%.2fx", it) }
            ) { v ->
                onSetGarmentPhysics(targetId, physSpec.copy(windMultiplier = v))
            }

            HorizontalDivider(color = LuxuryColors.SubtleDivider)

            // Pattern & Cut Tailoring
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
                        TouchPillChip(
                            label = Strings.t(lang, "cut_$cut"),
                            selected = currentSpec.cut == cut,
                            onClick = { onApplyCutPreset(targetId, cut) },
                            modifier = Modifier.testTag("cut_$cut")
                        )
                    }
                }
                HorizontalDivider(color = LuxuryColors.SubtleDivider)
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
                    TouchPillChip(
                        label = Strings.t(lang, "pat_$pat"),
                        selected = currentSpec.pattern == pat,
                        onClick = { onSetShirtStyle(targetId, currentSpec.copy(pattern = pat)) },
                        modifier = Modifier.testTag("pattern_$pat")
                    )
                }
            }

            StudioSliderRow(
                label = Strings.t(lang, "hemFlare"),
                value = currentSpec.hemFlare,
                valueRange = -0.25f..0.65f,
                tag = "slider_hem_flare"
            ) { v ->
                onSetShirtStyle(targetId, currentSpec.copy(hemFlare = v))
            }

            StudioSliderRow(
                label = Strings.t(lang, "fitEase"),
                value = currentSpec.fitEase,
                valueRange = -0.08f..0.40f,
                tag = "slider_shirt_ease"
            ) { v ->
                onSetShirtStyle(targetId, currentSpec.copy(fitEase = v))
            }

            StudioSliderRow(
                label = Strings.t(lang, "hemLength"),
                value = currentSpec.hemLength,
                valueRange = -0.45f..0.30f,
                tag = "slider_shirt_hem"
            ) { v ->
                onSetShirtStyle(targetId, currentSpec.copy(hemLength = v))
            }

            if (activeItem.slot == "top") {
                StudioSliderRow(
                    label = Strings.t(lang, "sleeveLength"),
                    value = currentSpec.sleeveLength,
                    valueRange = -1f..1f,
                    tag = "slider_shirt_sleeve"
                ) { v ->
                    onSetShirtStyle(targetId, currentSpec.copy(sleeveLength = v))
                }
                StudioSliderRow(
                    label = Strings.t(lang, "necklineDepth"),
                    value = currentSpec.necklineDepth,
                    valueRange = 0f..1f,
                    tag = "slider_shirt_neck"
                ) { v ->
                    onSetShirtStyle(targetId, currentSpec.copy(necklineDepth = v))
                }
            }

            if (currentSpec.pattern != "solid") {
                StudioSliderRow(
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
