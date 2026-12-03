package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.graphics.Color
import com.example.core.gltf.ExportOptions
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.LuxuryColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportTabContent(
    uiState: CharacterUiState,
    onUpdateExportOptions: ((ExportOptions) -> ExportOptions) -> Unit,
    onExportGlb: () -> Unit,
    onSaveJson: () -> Unit,
    onLoadSettingsFile: () -> Unit,
    onShareCode: () -> Unit,
    onOpenLoadCodeDialog: () -> Unit
) {
    val lang = uiState.lang
    val opts = uiState.exportOptions

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Shape & Pose
        Surface(
            color = LuxuryColors.CardBg,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.border(1.dp, LuxuryColors.HairlineBorder, MaterialTheme.shapes.medium)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(Strings.t(lang, "exShape"), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val shapes = listOf("baked" to "exBaked", "morphs" to "exMorphs")
                    shapes.forEachIndexed { idx, (value, key) ->
                        SegmentedButton(
                            selected = opts.shape == value,
                            onClick = { onUpdateExportOptions { it.copy(shape = value) } },
                            shape = SegmentedButtonDefaults.itemShape(idx, shapes.size),
                            modifier = Modifier.testTag("export_shape_$value")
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

                Text(Strings.t(lang, "exPose"), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val poses = listOf("rest" to "exRest", "current" to "exCurrent")
                    poses.forEachIndexed { idx, (value, key) ->
                        SegmentedButton(
                            selected = opts.pose == value,
                            onClick = { onUpdateExportOptions { it.copy(pose = value) } },
                            shape = SegmentedButtonDefaults.itemShape(idx, poses.size),
                            modifier = Modifier.testTag("export_pose_$value")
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

                Text(Strings.t(lang, "exAnim"), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val anims = listOf("none" to "exAnimNone", "all" to "exAnimAll")
                    anims.forEachIndexed { idx, (value, key) ->
                        SegmentedButton(
                            selected = opts.animations == value,
                            onClick = { onUpdateExportOptions { it.copy(animations = value) } },
                            shape = SegmentedButtonDefaults.itemShape(idx, anims.size),
                            modifier = Modifier.testTag("export_anim_$value")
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

                AnimatedVisibility(visible = opts.animations == "all") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(Strings.t(lang, "exFps"), style = MaterialTheme.typography.titleSmall)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val fpsList = listOf(60, 30)
                            fpsList.forEachIndexed { idx, fps ->
                                SegmentedButton(
                                    selected = opts.fps == fps,
                                    onClick = { onUpdateExportOptions { it.copy(fps = fps) } },
                                    shape = SegmentedButtonDefaults.itemShape(idx, fpsList.size),
                                    modifier = Modifier.testTag("export_fps_$fps")
                                ) {
                                    Text("$fps fps", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                Text(Strings.t(lang, "exTex"), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val sizes = listOf(0 to Strings.t(lang, "exTexOrig"), 1024 to "1024 px", 512 to "512 px")
                    sizes.forEachIndexed { idx, (sz, label) ->
                        SegmentedButton(
                            selected = opts.textureSize == sz,
                            onClick = { onUpdateExportOptions { it.copy(textureSize = sz) } },
                            shape = SegmentedButtonDefaults.itemShape(idx, sizes.size),
                            modifier = Modifier.testTag("export_tex_$sz")
                        ) {
                            Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Included parts & optimization toggles
        Surface(
            color = LuxuryColors.CardBg,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.border(1.dp, LuxuryColors.HairlineBorder, MaterialTheme.shapes.medium)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ExportPartChip(Strings.t(lang, "exClothing"), opts.clothing, "ex_clothing") { c ->
                        onUpdateExportOptions { it.copy(clothing = c) }
                    }
                    ExportPartChip(Strings.t(lang, "exHair"), opts.hair, "ex_hair") { c ->
                        onUpdateExportOptions { it.copy(hair = c) }
                    }
                    ExportPartChip(Strings.t(lang, "exEyes"), opts.eyes, "ex_eyes") { c ->
                        onUpdateExportOptions { it.copy(eyes = c) }
                    }
                    ExportPartChip(Strings.t(lang, "exTeeth"), opts.teeth, "ex_teeth") { c ->
                        onUpdateExportOptions { it.copy(teeth = c) }
                    }
                    ExportPartChip(Strings.t(lang, "exTongue"), opts.tongue, "ex_tongue") { c ->
                        onUpdateExportOptions { it.copy(tongue = c) }
                    }
                    ExportPartChip(Strings.t(lang, "exBrows"), opts.brows, "ex_brows") { c ->
                        onUpdateExportOptions { it.copy(brows = c) }
                    }
                    ExportPartChip(Strings.t(lang, "exLashes"), opts.lashes, "ex_lashes") { c ->
                        onUpdateExportOptions { it.copy(lashes = c) }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ExportSwitchRow(
                    label = Strings.t(lang, "exRemoveHidden"),
                    checked = opts.removeHiddenSkin,
                    tag = "switch_remove_hidden"
                ) { c -> onUpdateExportOptions { it.copy(removeHiddenSkin = c) } }

                ExportSwitchRow(
                    label = Strings.t(lang, "exMerge"),
                    checked = opts.merge,
                    tag = "switch_merge"
                ) { c -> onUpdateExportOptions { it.copy(merge = c) } }
            }
        }

        // Primary GLB export button + progress
        Button(
            onClick = onExportGlb,
            enabled = uiState.isReady && !uiState.isExporting,
            colors = ButtonDefaults.buttonColors(
                containerColor = LuxuryColors.VioletStart,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 50.dp)
                .testTag("export_glb_button")
        ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(Strings.t(lang, "exButton"))
        }

        if (uiState.isExporting) {
            LinearProgressIndicator(
                progress = { uiState.exportProgress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (uiState.exportStatus != null) {
            Text(
                text = uiState.exportStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("export_status_text")
            )
        }

        Text(
            text = Strings.t(lang, "exNote"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // JSON / Share Code Settings section
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onSaveJson,
                enabled = uiState.isReady,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("save_json_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = Strings.t(lang, "exSaveJson"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            OutlinedButton(
                onClick = onLoadSettingsFile,
                enabled = uiState.isReady,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("load_settings_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = Strings.t(lang, "exLoadJson"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onShareCode,
                enabled = uiState.isReady,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("share_code_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = Strings.t(lang, "exShare"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            OutlinedButton(
                onClick = onOpenLoadCodeDialog,
                enabled = uiState.isReady,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("load_share_button")
            ) {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = Strings.t(lang, "exPasteCode"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ExportPartChip(
    label: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    FilterChip(
        selected = checked,
        onClick = { onCheckedChange(!checked) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = LuxuryColors.CardElevated,
            selectedContainerColor = LuxuryColors.VioletStart,
            selectedLabelColor = Color.White
        ),
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        modifier = Modifier.testTag(tag)
    )
}

@Composable
private fun ExportSwitchRow(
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
