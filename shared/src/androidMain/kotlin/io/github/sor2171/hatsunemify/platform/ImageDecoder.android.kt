package io.github.sor2171.hatsunemify.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.github.sor2171.hatsunemify.model.RgbImage
import kotlin.math.max
import kotlin.math.roundToInt

actual fun decodeAndScaleImage(bytes: ByteArray, maxDimension: Int): RgbImage {
    require(maxDimension > 0) { "maxDimension must be positive: $maxDimension" }
    val boundsOpts = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
    val origW = boundsOpts.outWidth
    val origH = boundsOpts.outHeight
    require(origW > 0 && origH > 0) { "Unable to decode image bytes" }

    var sampleSize = 1
    while (max(origW, origH) / (sampleSize * 2) >= maxDimension) {
        sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        ?: throw IllegalArgumentException("Failed to decode image bytes")

    var scaled: Bitmap? = null
    try {
        val w = decoded.width
        val h = decoded.height
        val targetBitmap = if (max(w, h) > maxDimension) {
            val scale = maxDimension.toFloat() / max(w, h).toFloat()
            val dstW = (w * scale).roundToInt().coerceIn(1, maxDimension)
            val dstH = (h * scale).roundToInt().coerceIn(1, maxDimension)
            Bitmap.createScaledBitmap(decoded, dstW, dstH, true).also { scaled = it }
        } else {
            decoded
        }
        val tw = targetBitmap.width
        val th = targetBitmap.height
        val pixels = IntArray(tw * th)
        targetBitmap.getPixels(pixels, 0, tw, 0, 0, tw, th)
        val rgb = ByteArray(tw * th * 3)
        var outIdx = 0
        for (i in pixels.indices) {
            val argb = pixels[i]
            rgb[outIdx++] = ((argb shr 16) and 0xFF).toByte()
            rgb[outIdx++] = ((argb shr 8) and 0xFF).toByte()
            rgb[outIdx++] = (argb and 0xFF).toByte()
        }
        return RgbImage(tw, th, rgb)
    } finally {
        val s = scaled
        if (s != null && s !== decoded && !s.isRecycled) {
            s.recycle()
        }
        if (!decoded.isRecycled) {
            decoded.recycle()
        }
    }
}
