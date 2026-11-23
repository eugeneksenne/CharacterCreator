package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.animation.Animator
import com.example.core.animation.Clips
import com.example.core.character.CharacterModel
import com.example.core.character.SliderDef
import com.example.core.gltf.ExportOptions
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.StudioTab
import com.example.ui.theme.MonoFont
import java.util.Locale

private data class ActiveColorEdit(
    val title: String,
    val initialHex: String,
    val onApply: (String) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioControlsPanel(
    uiState: CharacterUiState,
    onSelectTab: (StudioTab) -> Unit,
    onSelectCameraPreset: (String) -> Unit,
    onSetSex: (String) -> Unit,
    onSetSlider: (String, Float) -> Unit,
    onSetColor: (String, String) -> Unit,
    onSetHair: (String?) -> Unit,
    onSetHairCollide: (Boolean) -> Unit,
    onSetBlink: (Boolean) -> Unit,
    onSetLookMode: (String) -> Unit,
    onSetBreastPhysics: (Boolean) -> Unit,
    onWearItem: (String) -> Unit,
    onTakeOffSlot: (String) -> Unit,
    onSetUnderwear: (Boolean) -> Unit,
    onSetClothColor: (String, String?, String?) -> Unit,
    onSetClothEnabled: (Boolean) -> Unit,
    onSetWindStrength: (Float) -> Unit,
    onPlayClip: (String?) -> Unit,
    onTogglePause: () -> Unit,
    onJump: () -> Unit,
    onSetAnimSpeed: (Float) -> Unit,
    onSetIdleVary: (Boolean) -> Unit,
    onUpdateExportOptions: ((ExportOptions) -> ExportOptions) -> Unit,
    onExportGlb: () -> Unit,
    onSaveJson: () -> Unit,
    onLoadSettingsFile: () -> Unit,
    onShareCode: () -> Unit,
    onOpenLoadCodeDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = uiState.lang
    var activeColorEdit by remember { mutableStateOf<ActiveColorEdit?>(null) }

    activeColorEdit?.let { edit ->
        ColorPickerDialog(
            title = edit.title,
            initialHex = edit.initialHex,
            onColorChanged = edit.onApply,
            onDismiss = { activeColorEdit = null }
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PrimaryScrollableTabRow(
                selectedTabIndex = uiState.activeTab.ordinal,
                edgePadding = 8.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                StudioTab.entries.forEach { tab ->
                    val (labelKey, icon) = tabMeta(tab)
                    Tab(
                        selected = uiState.activeTab == tab,
                        onClick = { onSelectTab(tab) },
                        icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        text = { Text(Strings.t(lang, labelKey), maxLines = 1) },
                        modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (uiState.activeTab) {
                    StudioTab.BODY -> BodyTabContent(
                        uiState = uiState,
                        onSetSex = onSetSex,
                        onSetSlider = onSetSlider,
                        onSetBreastPhysics = onSetBreastPhysics
                    )

                    StudioTab.FACE -> FaceTabContent(
                        uiState = uiState,
                        onSelectCameraPreset = onSelectCameraPreset,
                        onSetSlider = onSetSlider
                    )

                    StudioTab.LOOK -> LookTabContent(
                        uiState = uiState,
                        onOpenColorPicker = { title, hex, onApply ->
                            activeColorEdit = ActiveColorEdit(title, hex, onApply)
                        },
                        onSetColor = onSetColor,
                        onSetHair = onSetHair,
                        onSetHairCollide = onSetHairCollide,
                        onSetBlink = onSetBlink,
                        onSetLookMode = onSetLookMode
                    )

                    StudioTab.CLOTHES -> ClothesTabContent(
                        uiState = uiState,
                        onWearItem = onWearItem,
                        onTakeOffSlot = onTakeOffSlot,
                        onSetUnderwear = onSetUnderwear,
                        onSetClothColor = onSetClothColor,
                        onSetClothEnabled = onSetClothEnabled,
                        onSetWindStrength = onSetWindStrength,
                        onOpenColorPicker = { title, hex, onApply ->
                            activeColorEdit = ActiveColorEdit(title, hex, onApply)
                        }
                    )

                    StudioTab.MOTION -> MotionTabContent(
                        uiState = uiState,
                        onPlayClip = onPlayClip,
                        onTogglePause = onTogglePause,
                        onJump = onJump,
                        onSetAnimSpeed = onSetAnimSpeed,
                        onSetIdleVary = onSetIdleVary
                    )

                    StudioTab.EXPORT -> ExportTabContent(
                        uiState = uiState,
                        onUpdateExportOptions = onUpdateExportOptions,
                        onExportGlb = onExportGlb,
                        onSaveJson = onSaveJson,
                        onLoadSettingsFile = onLoadSettingsFile,
                        onShareCode = onShareCode,
                        onOpenLoadCodeDialog = onOpenLoadCodeDialog
                    )
                }
            }
        }
    }
}

private fun tabMeta(tab: StudioTab): Pair<String, ImageVector> = when (tab) {
    StudioTab.BODY -> "tabBody" to Icons.Rounded.AccessibilityNew
    StudioTab.FACE -> "tabFace" to Icons.Rounded.Face
    StudioTab.LOOK -> "tabLook" to Icons.Rounded.Palette
    StudioTab.CLOTHES -> "tabClothes" to Icons.Rounded.Checkroom
    StudioTab.MOTION -> "tabMotion" to Icons.Rounded.DirectionsRun
    StudioTab.EXPORT -> "tabExport" to Icons.Rounded.FileUpload
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BodyTabContent(
    uiState: CharacterUiState,
    onSetSex: (String) -> Unit,
    onSetSlider: (String, Float) -> Unit,
    onSetBreastPhysics: (Boolean) -> Unit
) {
    val lang = uiState.lang

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(Strings.t(lang, "sex"), style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val options = listOf("male" to "sexMale", "female" to "sexFemale")
                options.forEachIndexed { idx, (sexKey, strKey) ->
                    SegmentedButton(
                        selected = uiState.sex == sexKey,
                        onClick = { onSetSex(sexKey) },
                        shape = SegmentedButtonDefaults.itemShape(idx, options.size),
                        modifier = Modifier.testTag("sex_$sexKey")
                    ) {
                        Text(Strings.t(lang, strKey))
                    }
                }
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (s in CharacterModel.BODY_SLIDERS) {
                MorphSliderRow(
                    label = Strings.t(lang, s.id),
                    value = uiState.values[s.id] ?: s.default,
                    tag = "slider_${s.id}",
                    onValueChange = { onSetSlider(s.id, it) }
                )
            }
        }
    }

    AnimatedVisibility(visible = uiState.sex == "female") {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(Strings.t(lang, "secBreast"), style = MaterialTheme.typography.titleSmall)
                for (s in CharacterModel.BREAST_SLIDERS) {
                    MorphSliderRow(
                        label = Strings.t(lang, s.id),
                        value = uiState.values[s.id] ?: s.default,
                        tag = "slider_${s.id}",
                        onValueChange = { onSetSlider(s.id, it) }
                    )
                }
                SwitchOptionRow(
                    label = Strings.t(lang, "breastPhysics"),
                    checked = uiState.breastPhysics,
                    tag = "switch_breast_physics",
                    onCheckedChange = onSetBreastPhysics
                )
            }
        }
    }
}

@Composable
private fun FaceTabContent(
    uiState: CharacterUiState,
    onSelectCameraPreset: (String) -> Unit,
    onSetSlider: (String, Float) -> Unit
) {
    val lang = uiState.lang
    OutlinedButton(
        onClick = { onSelectCameraPreset("face") },
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .testTag("focus_face_button")
    ) {
        Icon(Icons.Rounded.Face, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(Strings.t(lang, "cam_face"))
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (s in CharacterModel.FACE_SLIDERS) {
                MorphSliderRow(
                    label = Strings.t(lang, s.id),
                    value = uiState.values[s.id] ?: s.default,
                    tag = "slider_${s.id}",
                    onValueChange = { onSetSlider(s.id, it) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LookTabContent(
    uiState: CharacterUiState,
    onOpenColorPicker: (String, String, (String) -> Unit) -> Unit,
    onSetColor: (String, String) -> Unit,
    onSetHair: (String?) -> Unit,
    onSetHairCollide: (Boolean) -> Unit,
    onSetBlink: (Boolean) -> Unit,
    onSetLookMode: (String) -> Unit
) {
    val lang = uiState.lang

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ColorSwatchRow(
                label = Strings.t(lang, "skin"),
                hex = uiState.skinColor,
                tag = "color_row_skin"
            ) {
                onOpenColorPicker(Strings.t(lang, "skin"), uiState.skinColor) { hex ->
                    onSetColor("skin", hex)
                }
            }
            ColorSwatchRow(
                label = Strings.t(lang, "eyeColor"),
                hex = uiState.eyeColor,
                tag = "color_row_eyeColor"
            ) {
                onOpenColorPicker(Strings.t(lang, "eyeColor"), uiState.eyeColor) { hex ->
                    onSetColor("eyeColor", hex)
                }
            }
            ColorSwatchRow(
                label = Strings.t(lang, "hairColor"),
                hex = uiState.hairColor,
                tag = "color_row_hairColor"
            ) {
                onOpenColorPicker(Strings.t(lang, "hairColor"), uiState.hairColor) { hex ->
                    onSetColor("hairColor", hex)
                }
            }
            ColorSwatchRow(
                label = Strings.t(lang, "browColor"),
                hex = uiState.browColor,
                tag = "color_row_browColor"
            ) {
                onOpenColorPicker(Strings.t(lang, "browColor"), uiState.browColor) { hex ->
                    onSetColor("browColor", hex)
                }
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            var expanded by remember { mutableStateOf(false) }
            val currentHairLabel = if (uiState.currentHairId == null) {
                Strings.t(lang, "hairNone")
            } else {
                val style = uiState.hairStyles.firstOrNull { it.id == uiState.currentHairId }
                style?.label?.get(lang) ?: style?.label?.get("en") ?: uiState.currentHairId
            }

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded }
            ) {
                OutlinedTextField(
                    value = currentHairLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(Strings.t(lang, "hair")) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("hair_selector")
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(Strings.t(lang, "hairNone")) },
                        onClick = {
                            expanded = false
                            onSetHair(null)
                        }
                    )
                    for (style in uiState.hairStyles) {
                        val lbl = style.label[lang] ?: style.label["en"] ?: style.id
                        DropdownMenuItem(
                            text = { Text(lbl) },
                            onClick = {
                                expanded = false
                                onSetHair(style.id)
                            }
                        )
                    }
                }
            }

            SwitchOptionRow(
                label = Strings.t(lang, "hairCollide"),
                checked = uiState.hairCollide,
                tag = "switch_hair_collide",
                onCheckedChange = onSetHairCollide
            )

            SwitchOptionRow(
                label = Strings.t(lang, "blink"),
                checked = uiState.blink,
                tag = "switch_blink",
                onCheckedChange = onSetBlink
            )

            Text(Strings.t(lang, "look"), style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = listOf("off" to "lookOff", "camera" to "lookCamera", "touch" to "lookTouch")
                modes.forEachIndexed { idx, (mode, key) ->
                    SegmentedButton(
                        selected = uiState.lookMode == mode,
                        onClick = { onSetLookMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                        modifier = Modifier.testTag("look_$mode")
                    ) {
                        Text(
                            text = Strings.t(lang, key),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClothesTabContent(
    uiState: CharacterUiState,
    onWearItem: (String) -> Unit,
    onTakeOffSlot: (String) -> Unit,
    onSetUnderwear: (Boolean) -> Unit,
    onSetClothColor: (String, String?, String?) -> Unit,
    onSetClothEnabled: (Boolean) -> Unit,
    onSetWindStrength: (Float) -> Unit,
    onOpenColorPicker: (String, String, (String) -> Unit) -> Unit
) {
    val lang = uiState.lang
    val catalog = uiState.clothingCatalog

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SwitchOptionRow(
                label = Strings.t(lang, "underwearToggle"),
                checked = uiState.underwearEnabled,
                tag = "switch_underwear",
                onCheckedChange = onSetUnderwear
            )
            SwitchOptionRow(
                label = Strings.t(lang, "cloth"),
                checked = uiState.clothEnabled,
                tag = "switch_cloth_physics",
                onCheckedChange = onSetClothEnabled
            )
            MorphSliderRow(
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
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.small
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

    if (catalog != null) {
        val bySlot = remember(catalog) { catalog.items.groupBy { it.slot } }
        val wornSet = uiState.wornOutfit.toSet()

        for (slot in catalog.slots) {
            val allInSlot = bySlot[slot].orEmpty()
            val wornItem = allInSlot.firstOrNull { it.id in wornSet }
            val anyForSex = allInSlot.any { it.sex == null || it.sex == uiState.sex }
            if (!anyForSex && wornItem == null) continue

            val slotTitle = catalog.slotLabels[slot]?.get(lang)
                ?: catalog.slotLabels[slot]?.get("en")
                ?: slot.replaceFirstChar { it.uppercase() }
            val visibleItems = allInSlot.filter { it.sex == null || it.sex == uiState.sex || it.id == wornItem?.id }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    var expanded by remember(slot) { mutableStateOf(false) }
                    val selectedLabel = wornItem?.let { it.label[lang] ?: it.label["en"] ?: it.id }
                        ?: Strings.t(lang, "clothNone")

                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded }
                    ) {
                        OutlinedTextField(
                            value = selectedLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(slotTitle) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("slot_${slot}_selector")
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(Strings.t(lang, "clothNone")) },
                                onClick = {
                                    expanded = false
                                    onTakeOffSlot(slot)
                                }
                            )
                            for (item in visibleItems) {
                                val lbl = item.label[lang] ?: item.label["en"] ?: item.id
                                DropdownMenuItem(
                                    text = { Text(lbl) },
                                    onClick = {
                                        expanded = false
                                        onWearItem(item.id)
                                    }
                                )
                            }
                        }
                    }

                    if (wornItem != null) {
                        val c = uiState.clothColors[wornItem.id] ?: wornItem.colors
                        ColorSwatchRow(
                            label = Strings.t(lang, "clothPrimary"),
                            hex = c.primary,
                            tag = "cloth_primary_${wornItem.id}"
                        ) {
                            onOpenColorPicker("$slotTitle · ${Strings.t(lang, "clothPrimary")}", c.primary) { hex ->
                                onSetClothColor(wornItem.id, hex, null)
                            }
                        }
                        if (wornItem.colors.secondary != null) {
                            val sec = c.secondary ?: wornItem.colors.secondary
                            ColorSwatchRow(
                                label = Strings.t(lang, "clothSecondary"),
                                hex = sec,
                                tag = "cloth_secondary_${wornItem.id}"
                            ) {
                                onOpenColorPicker("$slotTitle · ${Strings.t(lang, "clothSecondary")}", sec) { hex ->
                                    onSetClothColor(wornItem.id, null, hex)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MotionTabContent(
    uiState: CharacterUiState,
    onPlayClip: (String?) -> Unit,
    onTogglePause: () -> Unit,
    onJump: () -> Unit,
    onSetAnimSpeed: (Float) -> Unit,
    onSetIdleVary: (Boolean) -> Unit
) {
    val lang = uiState.lang

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(Strings.t(lang, "anim"), style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = uiState.activeClip == null,
                    onClick = { onPlayClip(null) },
                    label = { Text(Strings.t(lang, "animNone"), style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("clip_none")
                )
                for (clipKey in Clips.CLIPS.keys) {
                    FilterChip(
                        selected = uiState.activeClip == clipKey,
                        onClick = { onPlayClip(clipKey) },
                        label = { Text(Strings.t(lang, "clip_$clipKey"), style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("clip_$clipKey")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onTogglePause,
                    enabled = uiState.activeClip != null,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("anim_play_pause")
                ) {
                    Icon(
                        imageVector = if (uiState.animPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(Strings.t(lang, if (uiState.animPaused) "play" else "pause"))
                }

                FilledTonalButton(
                    onClick = onJump,
                    enabled = uiState.isReady,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("anim_jump")
                ) {
                    Text(Strings.t(lang, "jumpNow"))
                }
            }

            MorphSliderRow(
                label = Strings.t(lang, "speed"),
                value = uiState.animSpeed,
                valueRange = Animator.SPEED_MIN..Animator.SPEED_MAX,
                tag = "slider_anim_speed",
                format = { String.format(Locale.US, "%.2fx", it) },
                onValueChange = onSetAnimSpeed
            )

            SwitchOptionRow(
                label = Strings.t(lang, "idleVary"),
                checked = uiState.idleVary,
                tag = "switch_idle_vary",
                onCheckedChange = onSetIdleVary
            )
        }
    }
}

@Composable
private fun MorphSliderRow(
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
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        )
    }
}

@Composable
private fun SwitchOptionRow(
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
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    hex: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = hex.uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFont,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(parseHexColorOrDefault(hex))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            )
        }
    }
}
