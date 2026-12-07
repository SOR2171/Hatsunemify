package io.github.sor2171.hatsunemify.model

import kotlin.math.floor
import kotlin.math.min

data class CropScale(
    val x: Float = 0f,
    val y: Float = 0f,
    val scale: Float = 1f,
) {
    fun apply(img: RgbImage, sidelen: Int): RgbImage {
        require(sidelen > 0) { "sidelen must be positive: $sidelen" }
        val (x0, y0, cs) = computeCropRect(img.width, img.height)
        if (cs == sidelen && x0 == 0 && y0 == 0 && img.width == sidelen && img.height == sidelen) {
            return RgbImage(sidelen, sidelen, img.rgb.copyOf())
        }
        val out = ByteArray(sidelen * sidelen * 3)
        resizeBilinear(
            src = img.rgb,
            srcWidth = img.width,
            channels = 3,
            x0 = x0,
            y0 = y0,
            cropSize = cs,
            dst = out,
            dstSize = sidelen,
        )
        return RgbImage(sidelen, sidelen, out)
    }

    fun applyWeights(weightMap: WeightMap, sidelen: Int): IntArray {
        require(sidelen > 0) { "sidelen must be positive: $sidelen" }
        val (x0, y0, cs) = computeCropRect(weightMap.width, weightMap.height)
        val outBytes = ByteArray(sidelen * sidelen)
        resizeBilinear(
            src = weightMap.weights,
            srcWidth = weightMap.width,
            channels = 1,
            x0 = x0,
            y0 = y0,
            cropSize = cs,
            dst = outBytes,
            dstSize = sidelen,
        )
        return IntArray(outBytes.size) { i -> outBytes[i].toInt() and 0xFF }
    }

    private fun computeCropRect(width: Int, height: Int): Triple<Int, Int, Int> {
        val s = scale.coerceAtLeast(1f)
        val baseSide = min(width, height).toFloat()
        val cropSide = floor(baseSide / s).coerceIn(1f, baseSide)
        val maxXOff = (width.toFloat() - cropSide).coerceAtLeast(0f)
        val maxYOff = (height.toFloat() - cropSide).coerceAtLeast(0f)
        val xn = (x.coerceIn(-1f, 1f) + 1f) * 0.5f
        val yn = (y.coerceIn(-1f, 1f) + 1f) * 0.5f
        val x0 = floor(xn * maxXOff).toInt()
        val y0 = floor(yn * maxYOff).toInt()
        return Triple(x0, y0, cropSide.toInt())
    }
}

private fun resizeBilinear(
    src: ByteArray,
    srcWidth: Int,
    channels: Int,
    x0: Int,
    y0: Int,
    cropSize: Int,
    dst: ByteArray,
    dstSize: Int,
) {
    if (cropSize == dstSize) {
        for (dy in 0 until dstSize) {
            val srcRowStart = ((y0 + dy) * srcWidth + x0) * channels
            val dstRowStart = dy * dstSize * channels
            src.copyInto(
                destination = dst,
                destinationOffset = dstRowStart,
                startIndex = srcRowStart,
                endIndex = srcRowStart + dstSize * channels,
            )
        }
        return
    }

    val scale = cropSize.toFloat() / dstSize.toFloat()
    val maxIdx = cropSize - 1
    for (dy in 0 until dstSize) {
        val sy = ((dy + 0.5f) * scale - 0.5f).coerceIn(0f, maxIdx.toFloat())
        val sy0 = floor(sy).toInt()
        val sy1 = min(sy0 + 1, maxIdx)
        val fy = sy - sy0
        val wy0 = 1f - fy

        for (dx in 0 until dstSize) {
            val sx = ((dx + 0.5f) * scale - 0.5f).coerceIn(0f, maxIdx.toFloat())
            val sx0 = floor(sx).toInt()
            val sx1 = min(sx0 + 1, maxIdx)
            val fx = sx - sx0
            val wx0 = 1f - fx

            val i00 = ((y0 + sy0) * srcWidth + (x0 + sx0)) * channels
            val i10 = ((y0 + sy0) * srcWidth + (x0 + sx1)) * channels
            val i01 = ((y0 + sy1) * srcWidth + (x0 + sx0)) * channels
            val i11 = ((y0 + sy1) * srcWidth + (x0 + sx1)) * channels
            val outIdx = (dy * dstSize + dx) * channels

            val w00 = wx0 * wy0
            val w10 = fx * wy0
            val w01 = wx0 * fy
            val w11 = fx * fy

            for (c in 0 until channels) {
                val v = (src[i00 + c].toInt() and 0xFF) * w00 +
                    (src[i10 + c].toInt() and 0xFF) * w10 +
                    (src[i01 + c].toInt() and 0xFF) * w01 +
                    (src[i11 + c].toInt() and 0xFF) * w11
                dst[outIdx + c] = (v + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
        }
    }
}
