package com.example.render

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.core.gltf.ProcessedTexture
import com.example.core.gltf.SettingsCodec
import com.example.core.gltf.TextureImageProcessor
import com.example.core.gltf.TintPlan
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class AndroidAssetProvider(private val assetManager: AssetManager) : AssetProvider {
    override fun readAsset(name: String): ByteArray =
        assetManager.open(name).use { it.readBytes() }

    override fun readOptionalAsset(name: String): ByteArray? = try {
        assetManager.open(name).use { it.readBytes() }
    } catch (_: Exception) {
        null
    }
}

class AndroidTextureImageProcessor : TextureImageProcessor {
    override fun processTexture(
        imageBytes: ByteArray,
        mimeType: String,
        maxSize: Int,
        plan: TintPlan,
        maskBytes: ByteArray?,
        forcePng: Boolean
    ): ProcessedTexture {
        val decoded = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
            ?: return ProcessedTexture(imageBytes, mimeType)

        val srcW = decoded.width
        val srcH = decoded.height
        val scale = if (maxSize > 0) min(1f, maxSize.toFloat() / max(srcW, srcH)) else 1f
        val dstW = max(1, (srcW * scale).roundToInt())
        val dstH = max(1, (srcH * scale).roundToInt())

        val working = if (dstW != srcW || dstH != srcH) {
            Bitmap.createScaledBitmap(decoded, dstW, dstH, true).also {
                if (decoded !== it) decoded.recycle()
            }
        } else if (decoded.config != Bitmap.Config.ARGB_8888 || !decoded.isMutable) {
            decoded.copy(Bitmap.Config.ARGB_8888, true).also {
                if (decoded !== it) decoded.recycle()
            }
        } else {
            decoded
        }

        val rgba = ByteArray(dstW * dstH * 4)
        working.copyPixelsToBuffer(ByteBuffer.wrap(rgba))

        if (plan.bake) {
            var mask: ByteArray? = null
            if (maskBytes != null && maskBytes.isNotEmpty() && plan.secondaryMul != null) {
                BitmapFactory.decodeByteArray(maskBytes, 0, maskBytes.size)?.let { mBmp ->
                    val scaledMask = if (mBmp.width != dstW || mBmp.height != dstH) {
                        Bitmap.createScaledBitmap(mBmp, dstW, dstH, true).also {
                            if (mBmp !== it) mBmp.recycle()
                        }
                    } else if (mBmp.config != Bitmap.Config.ARGB_8888) {
                        mBmp.copy(Bitmap.Config.ARGB_8888, false).also { mBmp.recycle() }
                    } else mBmp
                    val mRgba = ByteArray(dstW * dstH * 4)
                    scaledMask.copyPixelsToBuffer(ByteBuffer.wrap(mRgba))
                    scaledMask.recycle()
                    mask = ByteArray(dstW * dstH) { k -> mRgba[k * 4] }
                }
            }
            SettingsCodec.bakeTintPixels(rgba, plan, mask)
            working.copyPixelsFromBuffer(ByteBuffer.wrap(rgba))
        }

        val outMime = if (forcePng || mimeType == "image/png") "image/png" else "image/jpeg"
        val format = if (outMime == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val baos = ByteArrayOutputStream()
        working.compress(format, 92, baos)
        working.recycle()
        return ProcessedTexture(baos.toByteArray(), outMime)
    }
}
