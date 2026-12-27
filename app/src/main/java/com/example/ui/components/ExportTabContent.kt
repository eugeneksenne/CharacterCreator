package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.gltf.ExportOptions
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.LuxuryColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportTabContent(
    uiState: CharacterUiState,
    onSaveCurrentLook: () -> Unit,
    onLoadSavedLook: (String) -> Unit,
    onDuplicateSavedLook: (String) -> Unit,
    onRenameSavedLook: (String, String) -> Unit,
    onDeleteSavedLook: (String) -> Unit,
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
        SavedGalleryCard(
            items = uiState.savedCharacters,
            lang = lang,
            isReady = uiState.isReady,
            onSaveCurrentLook = onSaveCurrentLook,
            onLoadLook = onLoadSavedLook,
            onDuplicateLook = onDuplicateSavedLook,
            onRenameLook = onRenameSavedLook,
            onDeleteLook = onDeleteSavedLook
        )

        // Shape, Pose, Animations & Textures
        StudioSectionCard {
            Text(Strings.t(lang, "exShape"), style = MaterialTheme.typography.titleSmall, color = Color.White)
            StudioSegmentedPill(
                options = listOf(
                    "baked" to Strings.t(lang, "exBaked"),
                    "morphs" to Strings.t(lang, "exMorphs")
                ),
                selectedKey = opts.shape,
                tagPrefix = "export_shape",
                onSelect = { v -> onUpdateExportOptions { it.copy(shape = v) } }
            )

            Text(Strings.t(lang, "exPose"), style = MaterialTheme.typography.titleSmall, color = Color.White)
            StudioSegmentedPill(
                options = listOf(
                    "rest" to Strings.t(lang, "exRest"),
                    "current" to Strings.t(lang, "exCurrent")
                ),
                selectedKey = opts.pose,
                tagPrefix = "export_pose",
                onSelect = { v -> onUpdateExportOptions { it.copy(pose = v) } }
            )

            Text(Strings.t(lang, "exAnim"), style = MaterialTheme.typography.titleSmall, color = Color.White)
            StudioSegmentedPill(
                options = listOf(
                    "none" to Strings.t(lang, "exAnimNone"),
                    "all" to Strings.t(lang, "exAnimAll")
                ),
                selectedKey = opts.animations,
                tagPrefix = "export_anim",
                onSelect = { v -> onUpdateExportOptions { it.copy(animations = v) } }
            )

            AnimatedVisibility(visible = opts.animations == "all") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Strings.t(lang, "exFps"), style = MaterialTheme.typography.titleSmall, color = Color.White)
                    StudioSegmentedPill(
                        options = listOf("60" to "60 fps", "30" to "30 fps"),
                        selectedKey = opts.fps.toString(),
                        tagPrefix = "export_fps",
                        onSelect = { v -> onUpdateExportOptions { it.copy(fps = v.toInt()) } }
                    )
                }
            }

            Text(Strings.t(lang, "exTex"), style = MaterialTheme.typography.titleSmall, color = Color.White)
            StudioSegmentedPill(
                options = listOf(
                    "0" to Strings.t(lang, "exTexOrig"),
                    "1024" to "1024 px",
                    "512" to "512 px"
                ),
                selectedKey = opts.textureSize.toString(),
                tagPrefix = "export_tex",
                onSelect = { v -> onUpdateExportOptions { it.copy(textureSize = v.toInt()) } }
            )
        }

        // Included parts & optimization toggles
        StudioSectionCard {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TouchPillChip(
                    label = Strings.t(lang, "exClothing"),
                    selected = opts.clothing,
                    onClick = { onUpdateExportOptions { it.copy(clothing = !it.clothing) } },
                    modifier = Modifier.testTag("ex_clothing")
                )
                TouchPillChip(
                    label = Strings.t(lang, "exHair"),
                    selected = opts.hair,
                    onClick = { onUpdateExportOptions { it.copy(hair = !it.hair) } },
                    modifier = Modifier.testTag("ex_hair")
                )
                TouchPillChip(
                    label = Strings.t(lang, "exEyes"),
                    selected = opts.eyes,
                    onClick = { onUpdateExportOptions { it.copy(eyes = !it.eyes) } },
                    modifier = Modifier.testTag("ex_eyes")
                )
                TouchPillChip(
                    label = Strings.t(lang, "exTeeth"),
                    selected = opts.teeth,
                    onClick = { onUpdateExportOptions { it.copy(teeth = !it.teeth) } },
                    modifier = Modifier.testTag("ex_teeth")
                )
                TouchPillChip(
                    label = Strings.t(lang, "exTongue"),
                    selected = opts.tongue,
                    onClick = { onUpdateExportOptions { it.copy(tongue = !it.tongue) } },
                    modifier = Modifier.testTag("ex_tongue")
                )
                TouchPillChip(
                    label = Strings.t(lang, "exBrows"),
                    selected = opts.brows,
                    onClick = { onUpdateExportOptions { it.copy(brows = !it.brows) } },
                    modifier = Modifier.testTag("ex_brows")
                )
                TouchPillChip(
                    label = Strings.t(lang, "exLashes"),
                    selected = opts.lashes,
                    onClick = { onUpdateExportOptions { it.copy(lashes = !it.lashes) } },
                    modifier = Modifier.testTag("ex_lashes")
                )
            }

            HorizontalDivider(color = LuxuryColors.SubtleDivider)

            StudioSwitchRow(
                label = Strings.t(lang, "exRemoveHidden"),
                checked = opts.removeHiddenSkin,
                tag = "switch_remove_hidden"
            ) { c -> onUpdateExportOptions { it.copy(removeHiddenSkin = c) } }

            StudioSwitchRow(
                label = Strings.t(lang, "exMerge"),
                checked = opts.merge,
                tag = "switch_merge"
            ) { c -> onUpdateExportOptions { it.copy(merge = c) } }
        }

        // Primary GLB export button + progress
        Button(
            onClick = onExportGlb,
            enabled = uiState.isReady && !uiState.isExporting,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = LuxuryColors.VioletStart,
                contentColor = LuxuryColors.OnAccent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .testTag("export_glb_button")
        ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(Strings.t(lang, "exButton"), style = MaterialTheme.typography.titleSmall)
        }

        if (uiState.isExporting) {
            LinearProgressIndicator(
                progress = { uiState.exportProgress.coerceIn(0f, 1f) },
                color = LuxuryColors.VioletBright,
                trackColor = LuxuryColors.HairlineBorder,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (uiState.exportStatus != null) {
            Text(
                text = uiState.exportStatus,
                style = MaterialTheme.typography.bodySmall,
                color = LuxuryColors.CoolMint,
                modifier = Modifier.testTag("export_status_text")
            )
        }

        Text(
            text = Strings.t(lang, "exNote"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        HorizontalDivider(color = LuxuryColors.SubtleDivider)

        // JSON / Share Code Settings actions
        val outlineBorder = BorderStroke(1.dp, LuxuryColors.SubtleDivider)
        val btnShape = RoundedCornerShape(14.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onSaveJson,
                enabled = uiState.isReady,
                shape = btnShape,
                border = outlineBorder,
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
                shape = btnShape,
                border = outlineBorder,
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
                shape = btnShape,
                border = outlineBorder,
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
                shape = btnShape,
                border = outlineBorder,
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
