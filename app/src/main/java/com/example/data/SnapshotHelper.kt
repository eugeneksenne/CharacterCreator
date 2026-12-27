package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.core.gltf.SettingsCodec
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

object SnapshotHelper {

    fun scaleThumbnail(source: Bitmap, maxWidth: Int = 256, maxHeight: Int = 320): Bitmap {
        val sw = source.width.coerceAtLeast(1)
        val sh = source.height.coerceAtLeast(1)
        val scale = min(maxWidth.toFloat() / sw, maxHeight.toFloat() / sh).coerceAtMost(1f)
        val tw = (sw * scale).toInt().coerceAtLeast(1)
        val th = (sh * scale).toInt().coerceAtLeast(1)
        return if (tw == sw && th == sh) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            Bitmap.createScaledBitmap(source, tw, th, true)
        }
    }

    fun composeAvatarCard(
        rawBitmap: Bitmap,
        title: String,
        subtitle: String,
        moodLabel: String,
        moodAccentHex: String
    ): Bitmap {
        val cardW = 1080
        val cardH = 1440
        val out = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val accentColor = runCatching { Color.parseColor(moodAccentHex) }
            .getOrDefault(Color.parseColor("#7C3AED"))

        // Deep obsidian studio gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, cardW.toFloat(), cardH.toFloat(),
                intArrayOf(
                    Color.parseColor("#0B0C14"),
                    Color.parseColor("#131524"),
                    Color.parseColor("#090A10")
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, cardW.toFloat(), cardH.toFloat(), bgPaint)

        // Subtle mood glow behind frame
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 46
        }
        canvas.drawCircle(cardW * 0.5f, cardH * 0.36f, cardW * 0.52f, glowPaint)

        // Framed portrait viewport
        val pad = 64f
        val frameTop = 76f
        val frameBottom = cardH - 252f
        val frameRect = RectF(pad, frameTop, cardW - pad, frameBottom)
        val frameRadius = 48f

        val clipPath = Path().apply {
            addRoundRect(frameRect, frameRadius, frameRadius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        // Center-crop raw GL snapshot into portrait frame
        val srcW = rawBitmap.width.toFloat().coerceAtLeast(1f)
        val srcH = rawBitmap.height.toFloat().coerceAtLeast(1f)
        val dstW = frameRect.width()
        val dstH = frameRect.height()
        val srcAspect = srcW / srcH
        val dstAspect = dstW / dstH
        val srcRect = if (srcAspect > dstAspect) {
            val cropW = srcH * dstAspect
            val left = ((srcW - cropW) * 0.5f).toInt()
            Rect(left, 0, (left + cropW).toInt(), rawBitmap.height)
        } else {
            val cropH = srcW / dstAspect
            val top = ((srcH - cropH) * 0.30f).toInt().coerceAtLeast(0)
            val bottom = (top + cropH).toInt().coerceAtMost(rawBitmap.height)
            Rect(0, top, rawBitmap.width, bottom)
        }
        canvas.drawBitmap(rawBitmap, srcRect, frameRect, Paint(Paint.FILTER_BITMAP_FLAG))

        // Bottom gradient vignette inside frame
        val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, frameRect.bottom - 220f, 0f, frameRect.bottom,
                Color.TRANSPARENT,
                Color.parseColor("#B808090E"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(frameRect.left, frameRect.bottom - 220f, frameRect.right, frameRect.bottom, vigPaint)
        canvas.restore()

        // Frame border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(65, 255, 255, 255)
        }
        canvas.drawRoundRect(frameRect, frameRadius, frameRadius, borderPaint)

        // Top-left mood pill badge inside frame
        val badgeText = moodLabel.uppercase()
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val textBounds = Rect()
        badgeTextPaint.getTextBounds(badgeText, 0, badgeText.length, textBounds)
        val bx = frameRect.left + 32f
        val by = frameRect.top + 32f
        val badgeRect = RectF(bx, by, bx + textBounds.width() + 72f, by + 54f)
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 12, 13, 22)
        }
        canvas.drawRoundRect(badgeRect, 27f, 27f, badgeBg)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        canvas.drawCircle(bx + 26f, badgeRect.centerY(), 8f, dotPaint)
        canvas.drawText(
            badgeText,
            bx + 46f,
            badgeRect.centerY() + textBounds.height() * 0.36f,
            badgeTextPaint
        )

        // Accent bar & title block below frame
        val barRect = RectF(pad, frameBottom + 44f, pad + 84f, frameBottom + 54f)
        canvas.drawRoundRect(barRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor })

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val safeTitle = title.ifBlank { "My Look" }.take(26)
        canvas.drawText(safeTitle, pad, frameBottom + 122f, titlePaint)

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 220, 223, 238)
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        canvas.drawText(subtitle, pad, frameBottom + 170f, subtitlePaint)

        // Minimal right-aligned brand tag
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 26f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        canvas.drawText("3D STUDIO", cardW - pad, frameBottom + 120f, tagPaint)

        return out
    }

    fun saveToGallery(context: Context, bitmap: Bitmap, displayName: String): Result<String> {
        val safeName = SettingsCodec.sanitizeName(displayName).ifBlank { "avatar_look" }
        val fileName = "${safeName}_${System.currentTimeMillis()}.png"
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/CharacterCreator"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create gallery entry")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            error("PNG compression failed")
                        }
                    } ?: error("Unable to open gallery output stream")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
                fileName
            } else {
                // Zero-permission app-scoped pictures dir on API 24-28
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: File(context.filesDir, "pictures")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        error("PNG compression failed")
                    }
                }
                file.name
            }
        }
    }

    fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        chooserTitle: String
    ): Result<Unit> = runCatching {
        val dir = File(context.cacheDir, "snapshots")
        if (!dir.exists()) dir.mkdirs()
        // Keep cache tidy by removing old temporary captures
        dir.listFiles()?.forEach { f ->
            if (System.currentTimeMillis() - f.lastModified() > 24L * 60L * 60L * 1000L) {
                f.delete()
            }
        }
        val safeName = SettingsCodec.sanitizeName(fileName).ifBlank { "avatar_look" }
        val file = File(dir, "${safeName}.png")
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                error("PNG compression failed")
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
