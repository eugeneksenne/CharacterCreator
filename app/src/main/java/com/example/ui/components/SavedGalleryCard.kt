package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SavedCharacterMeta
import com.example.render.StageMood
import com.example.ui.Strings
import com.example.ui.theme.FindlytsColors
import com.example.ui.theme.LuxuryColors
import java.io.File

@Composable
fun SavedGalleryCard(
    items: List<SavedCharacterMeta>,
    lang: String,
    isReady: Boolean,
    onSaveCurrentLook: () -> Unit,
    onLoadLook: (String) -> Unit,
    onDuplicateLook: (String) -> Unit,
    onRenameLook: (String, String) -> Unit,
    onDeleteLook: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val baseDir = remember(context) { File(context.filesDir, "saved_characters") }
    var renameTarget by remember { mutableStateOf<SavedCharacterMeta?>(null) }
    var renameInput by remember { mutableStateOf("") }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = FindlytsColors.Card,
            titleContentColor = FindlytsColors.TextPrimary,
            title = { Text(Strings.t(lang, "renameBtn")) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { if (it.length <= 32) renameInput = it },
                    singleLine = true,
                    label = { Text(Strings.t(lang, "saveLookHint")) },
                    modifier = Modifier.testTag("rename_outfit_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameLook(target.id, renameInput)
                        renameTarget = null
                    },
                    modifier = Modifier.testTag("rename_outfit_confirm")
                ) {
                    Text("OK", color = FindlytsColors.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(Strings.t(lang, "close"), color = FindlytsColors.TextSecondary)
                }
            }
        )
    }

    StudioSectionCard(
        modifier = modifier,
        title = Strings.t(lang, "savedGalleryTitle"),
        icon = Icons.Rounded.CollectionsBookmark,
        iconTint = FindlytsColors.TextPrimary,
        trailing = {
            if (items.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(FindlytsColors.CardHover)
                        .border(1.dp, FindlytsColors.Stroke, RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = items.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = FindlytsColors.TextPrimary
                    )
                }
            }
        }
    ) {
        Button(
            onClick = onSaveCurrentLook,
            enabled = isReady,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = FindlytsColors.Accent,
                contentColor = FindlytsColors.OnAccent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("save_slot_btn")
        ) {
            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(Strings.t(lang, "saveLookBtn"), style = MaterialTheme.typography.labelLarge)
        }

        if (items.isEmpty()) {
            Text(
                text = Strings.t(lang, "savedGalleryEmpty"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            val rows = remember(items) { items.chunked(2) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { meta ->
                            SavedCharacterTile(
                                meta = meta,
                                lang = lang,
                                thumbFile = File(baseDir, "${meta.id}_thumb.png"),
                                onLoad = { onLoadLook(meta.id) },
                                onDuplicate = { onDuplicateLook(meta.id) },
                                onRename = {
                                    renameInput = meta.name
                                    renameTarget = meta
                                },
                                onDelete = { onDeleteLook(meta.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedCharacterTile(
    meta: SavedCharacterMeta,
    lang: String,
    thumbFile: File,
    onLoad: () -> Unit,
    onDuplicate: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mood = StageMood.fromId(meta.stageMoodId)
    val accentColor = remember(mood.accentHex) {
        runCatching { Color(android.graphics.Color.parseColor(mood.accentHex)) }
            .getOrDefault(FindlytsColors.TextSecondary)
    }
    val thumbBitmap = remember(meta.id, meta.savedAtMillis, thumbFile.exists()) {
        if (thumbFile.exists()) {
            runCatching { BitmapFactory.decodeFile(thumbFile.absolutePath) }.getOrNull()
        } else null
    }
    val colLabel = if (meta.collection == "women") Strings.t(lang, "col_women") else Strings.t(lang, "col_men")

    val shape = RoundedCornerShape(14.dp)
    Surface(
        color = FindlytsColors.Canvas,
        shape = shape,
        border = BorderStroke(1.dp, FindlytsColors.Stroke),
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onLoad)
            .testTag("saved_load_${meta.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.84f)
                    .background(FindlytsColors.CardHover)
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap.asImageBitmap(),
                        contentDescription = meta.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = meta.name,
                            tint = FindlytsColors.TextMuted,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xD40A0B0E))
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = Strings.t(lang, mood.labelKey),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("saved_delete_${meta.id}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0xA608090E))
                            .border(1.dp, LuxuryColors.GlassStroke, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = Strings.t(lang, "deleteLookBtn"),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = meta.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = FindlytsColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = colLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = FindlytsColors.TextSecondary,
                    maxLines = 1
                )
                // Accessible 48dp rename / duplicate row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onRename,
                        modifier = Modifier.testTag("saved_rename_${meta.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = Strings.t(lang, "renameBtn"),
                            tint = FindlytsColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDuplicate,
                        modifier = Modifier.testTag("saved_duplicate_${meta.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = Strings.t(lang, "duplicateBtn"),
                            tint = FindlytsColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
