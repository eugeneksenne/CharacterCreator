package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SnapshotHelper
import com.example.render.StageMood
import com.example.ui.Strings
import com.example.ui.theme.LuxuryColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SnapshotPreviewDialog(
    rawBitmap: Bitmap,
    lang: String,
    sex: String,
    stageMood: StageMood,
    defaultName: String,
    onSaveToLocalGallery: (name: String, thumbnail: Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf("card") }
    var lookName by remember(defaultName) { mutableStateOf(defaultName) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }

    val moodLabel = Strings.t(lang, stageMood.labelKey)
    val subtitle = "${if (sex == "female") Strings.t(lang, "sexFemale") else Strings.t(lang, "sexMale")} · $moodLabel"

    val cardBitmap = remember(rawBitmap, lookName, subtitle, moodLabel, stageMood.accentHex) {
        SnapshotHelper.composeAvatarCard(
            rawBitmap = rawBitmap,
            title = lookName.ifBlank { defaultName },
            subtitle = subtitle,
            moodLabel = moodLabel,
            moodAccentHex = stageMood.accentHex
        )
    }

    val activeBitmap = if (mode == "card") cardBitmap else rawBitmap

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = LuxuryColors.CardBg,
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(1.dp, LuxuryColors.GlassStroke),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .testTag("snapshot_preview_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Strings.t(lang, "snapshotTitle"),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("snapshot_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = Strings.t(lang, "close"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                StudioSegmentedPill(
                    options = listOf(
                        "card" to Strings.t(lang, "snapshotCard"),
                        "photo" to Strings.t(lang, "snapshotPhoto")
                    ),
                    selectedKey = mode,
                    tagPrefix = "snapshot_mode",
                    onSelect = { mode = it }
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(LuxuryColors.Obsidian)
                        .border(1.dp, LuxuryColors.SubtleDivider, RoundedCornerShape(18.dp))
                ) {
                    Image(
                        bitmap = activeBitmap.asImageBitmap(),
                        contentDescription = Strings.t(lang, "snapshotTitle"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(
                                (activeBitmap.width.toFloat() / activeBitmap.height.coerceAtLeast(1))
                                    .coerceIn(0.6f, 1.4f),
                                matchHeightConstraintsFirst = true
                            )
                    )
                }

                OutlinedTextField(
                    value = lookName,
                    onValueChange = { if (it.length <= 28) lookName = it },
                    singleLine = true,
                    label = { Text(Strings.t(lang, "saveLookHint")) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LuxuryColors.VioletBright,
                        unfocusedBorderColor = LuxuryColors.SubtleDivider,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snapshot_name_input")
                )

                statusText?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (statusIsError) MaterialTheme.colorScheme.error else LuxuryColors.CoolMint,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("snapshot_status_text")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !isWorking,
                        onClick = {
                            isWorking = true
                            val target = activeBitmap
                            val name = lookName.ifBlank { defaultName }
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    SnapshotHelper.saveToGallery(context, target, name)
                                }
                                isWorking = false
                                res.onSuccess {
                                    statusIsError = false
                                    statusText = Strings.t(lang, "snapshotSavedOk")
                                }.onFailure { err ->
                                    statusIsError = true
                                    statusText = err.message ?: Strings.t(lang, "snapshotSaveErr")
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LuxuryColors.SubtleDivider),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("snapshot_save_btn")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = Strings.t(lang, "snapshotSaveGallery"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        enabled = !isWorking,
                        onClick = {
                            val target = activeBitmap
                            val name = lookName.ifBlank { defaultName }
                            val res = SnapshotHelper.shareBitmap(
                                context = context,
                                bitmap = target,
                                fileName = name,
                                chooserTitle = Strings.t(lang, "snapshotShare")
                            )
                            res.onFailure { err ->
                                statusIsError = true
                                statusText = err.message ?: Strings.t(lang, "snapshotSaveErr")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LuxuryColors.VioletStart,
                            contentColor = LuxuryColors.OnAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("snapshot_share_btn")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = Strings.t(lang, "snapshotShare"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    enabled = !isWorking,
                    onClick = {
                        onSaveToLocalGallery(lookName.ifBlank { defaultName }, rawBitmap)
                        statusIsError = false
                        statusText = Strings.t(lang, "snapshotSavedSlotOk")
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, LuxuryColors.VioletBright.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("snapshot_bookmark_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        tint = LuxuryColors.VioletBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = Strings.t(lang, "snapshotSaveSlot"),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
