package io.github.sor2171.hatsunemify.model

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Downscales this image proportionally with bilinear filtering so that `max(width, height) <= maxDimension`.
 */
fun RgbImage.downscaleToMaxDimension(maxDimension: Int): RgbImage {
    require(maxDimension > 0) { "maxDimension must be positive: $maxDimension" }
    val longest = max(width, height)
    if (longest <= maxDimension) {
        return this
    }
    val scale = maxDimension.toFloat() / longest.toFloat()
    val dstWidth = (width * scale).roundToInt().coerceIn(1, maxDimension)
    val dstHeight = (height * scale).roundToInt().coerceIn(1, maxDimension)
    val dst = ByteArray(dstWidth * dstHeight * 3)

    val xRatio = width.toFloat() / dstWidth.toFloat()
    val yRatio = height.toFloat() / dstHeight.toFloat()
    val maxSrcX = width - 1
    val maxSrcY = height - 1

    for (dy in 0 until dstHeight) {
        val sy = ((dy + 0.5f) * yRatio - 0.5f).coerceIn(0f, maxSrcY.toFloat())
        val sy0 = floor(sy).toInt()
        val sy1 = min(sy0 + 1, maxSrcY)
        val fy = sy - sy0
        val wy0 = 1f - fy

        for (dx in 0 until dstWidth) {
            val sx = ((dx + 0.5f) * xRatio - 0.5f).coerceIn(0f, maxSrcX.toFloat())
            val sx0 = floor(sx).toInt()
            val sx1 = min(sx0 + 1, maxSrcX)
            val fx = sx - sx0
            val wx0 = 1f - fx

            val i00 = (sy0 * width + sx0) * 3
            val i10 = (sy0 * width + sx1) * 3
            val i01 = (sy1 * width + sx0) * 3
            val i11 = (sy1 * width + sx1) * 3
            val outIdx = (dy * dstWidth + dx) * 3

            val w00 = wx0 * wy0
            val w10 = fx * wy0
            val w01 = wx0 * fy
            val w11 = fx * fy

            for (c in 0 until 3) {
                val v = (rgb[i00 + c].toInt() and 0xFF) * w00 +
                    (rgb[i10 + c].toInt() and 0xFF) * w10 +
                    (rgb[i01 + c].toInt() and 0xFF) * w01 +
                    (rgb[i11 + c].toInt() and 0xFF) * w11
                dst[outIdx + c] = (v + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
        }
    }

    return RgbImage(dstWidth, dstHeight, dst)
}

/**
 * Blends [source] and [target] of matching dimensions using `(1 - alpha) * source + alpha * target`.
 */
fun blendRgbOverlay(source: RgbImage, target: RgbImage, targetAlpha: Float): RgbImage {
    require(source.width == target.width && source.height == target.height) {
        "Image dimensions must match: ${source.width}x${source.height} vs ${target.width}x${target.height}"
    }
    val alpha = targetAlpha.coerceIn(0f, 1f)
    val invAlpha = 1f - alpha
    val out = ByteArray(source.rgb.size)
    for (i in out.indices) {
        val s = source.rgb[i].toInt() and 0xFF
        val t = target.rgb[i].toInt() and 0xFF
        out[i] = (s * invAlpha + t * alpha + 0.5f).toInt().coerceIn(0, 255).toByte()
    }
    return RgbImage(source.width, source.height, out)
}
