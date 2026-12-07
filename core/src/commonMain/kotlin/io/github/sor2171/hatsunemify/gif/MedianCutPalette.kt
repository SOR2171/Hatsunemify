package io.github.sor2171.hatsunemify.gif

import kotlin.math.max
import kotlin.math.min

/**
 * Pure KMP 256-color Median Cut palette quantizer with a lazy 5-5-5 RGB lookup cache.
 */
class MedianCutPalette internal constructor(
    val paletteRgb: ByteArray,
    val colorCount: Int,
) {
    init {
        require(paletteRgb.size == PALETTE_BYTE_SIZE) {
            "Expected $PALETTE_BYTE_SIZE palette bytes, got ${paletteRgb.size}"
        }
        require(colorCount in 1..MAX_PALETTE_COLORS) {
            "colorCount must be in 1..$MAX_PALETTE_COLORS, got $colorCount"
        }
    }

    private val lut = IntArray(HISTOGRAM_BINS) { -1 }

    fun indexOf(r: Int, g: Int, b: Int): Int {
        val rc = r.coerceIn(0, 255)
        val gc = g.coerceIn(0, 255)
        val bc = b.coerceIn(0, 255)
        val bin = ((rc and 0xF8) shl 7) or ((gc and 0xF8) shl 2) or (bc ushr 3)
        val cached = lut[bin]
        if (cached >= 0) {
            return cached
        }
        // Use 5-5-5 bin center so cached index is order-independent.
        val qr = (rc and 0xF8) + 4
        val qg = (gc and 0xF8) + 4
        val qb = (bc and 0xF8) + 4
        var bestIdx = 0
        var bestDist = Int.MAX_VALUE
        var offset = 0
        for (i in 0 until colorCount) {
            val pr = paletteRgb[offset].toInt() and 0xFF
            val pg = paletteRgb[offset + 1].toInt() and 0xFF
            val pb = paletteRgb[offset + 2].toInt() and 0xFF
            val dr = qr - pr
            val dg = qg - pg
            val db = qb - pb
            val dist = dr * dr + dg * dg + db * db
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
                if (dist == 0) break
            }
            offset += 3
        }
        lut[bin] = bestIdx
        return bestIdx
    }

    /**
     * Single-pass nearest-neighbor downsample + palette quantization from RGBA8888 to indexed pixels.
     */
    fun quantizeRgbaNearest(
        srcRgba: ByteArray,
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int,
        dstIndexed: ByteArray,
    ) {
        require(srcWidth > 0 && srcHeight > 0) {
            "Source dimensions must be positive: ${srcWidth}x$srcHeight"
        }
        require(dstWidth > 0 && dstHeight > 0) {
            "Destination dimensions must be positive: ${dstWidth}x$dstHeight"
        }
        require(srcRgba.size == srcWidth * srcHeight * 4) {
            "Expected ${srcWidth * srcHeight * 4} RGBA bytes, got ${srcRgba.size}"
        }
        require(dstIndexed.size == dstWidth * dstHeight) {
            "Expected ${dstWidth * dstHeight} indexed bytes, got ${dstIndexed.size}"
        }

        val srcXMap = IntArray(dstWidth) { dx -> (dx * srcWidth) / dstWidth }
        var outIdx = 0
        for (dy in 0 until dstHeight) {
            val sy = (dy * srcHeight) / dstHeight
            val rowBase = sy * srcWidth
            for (dx in 0 until dstWidth) {
                val srcOffset = (rowBase + srcXMap[dx]) shl 2
                val r = srcRgba[srcOffset].toInt() and 0xFF
                val g = srcRgba[srcOffset + 1].toInt() and 0xFF
                val b = srcRgba[srcOffset + 2].toInt() and 0xFF
                dstIndexed[outIdx++] = indexOf(r, g, b).toByte()
            }
        }
    }

    companion object {
        const val MAX_PALETTE_COLORS: Int = 256
        const val PALETTE_BYTE_SIZE: Int = MAX_PALETTE_COLORS * 3
        private const val HISTOGRAM_BINS: Int = 32768

        fun fromRgbaFloats(
            colors: FloatArray,
            seedCount: Int,
            maxColors: Int = MAX_PALETTE_COLORS,
        ): MedianCutPalette {
            require(seedCount > 0) { "seedCount must be positive: $seedCount" }
            require(colors.size >= seedCount * 4) {
                "Expected at least ${seedCount * 4} RGBA floats, got ${colors.size}"
            }
            require(maxColors in 1..MAX_PALETTE_COLORS) {
                "maxColors must be in 1..$MAX_PALETTE_COLORS, got $maxColors"
            }

            val binCount = IntArray(HISTOGRAM_BINS)
            val sumR = LongArray(HISTOGRAM_BINS)
            val sumG = LongArray(HISTOGRAM_BINS)
            val sumB = LongArray(HISTOGRAM_BINS)

            var idx = 0
            for (i in 0 until seedCount) {
                val r = (colors[idx].coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                val g = (colors[idx + 1].coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                val b = (colors[idx + 2].coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                idx += 4
                val bin = ((r and 0xF8) shl 7) or ((g and 0xF8) shl 2) or (b ushr 3)
                binCount[bin]++
                sumR[bin] += r.toLong()
                sumG[bin] += g.toLong()
                sumB[bin] += b.toLong()
            }
            return buildFromHistogram(binCount, sumR, sumG, sumB, maxColors)
        }

        fun fromRgbBytes(
            rgb: ByteArray,
            maxColors: Int = MAX_PALETTE_COLORS,
        ): MedianCutPalette {
            require(rgb.isNotEmpty() && rgb.size % 3 == 0) {
                "Expected non-empty RGB byte array divisible by 3, got ${rgb.size}"
            }
            require(maxColors in 1..MAX_PALETTE_COLORS) {
                "maxColors must be in 1..$MAX_PALETTE_COLORS, got $maxColors"
            }

            val binCount = IntArray(HISTOGRAM_BINS)
            val sumR = LongArray(HISTOGRAM_BINS)
            val sumG = LongArray(HISTOGRAM_BINS)
            val sumB = LongArray(HISTOGRAM_BINS)

            var idx = 0
            while (idx < rgb.size) {
                val r = rgb[idx].toInt() and 0xFF
                val g = rgb[idx + 1].toInt() and 0xFF
                val b = rgb[idx + 2].toInt() and 0xFF
                idx += 3
                val bin = ((r and 0xF8) shl 7) or ((g and 0xF8) shl 2) or (b ushr 3)
                binCount[bin]++
                sumR[bin] += r.toLong()
                sumG[bin] += g.toLong()
                sumB[bin] += b.toLong()
            }
            return buildFromHistogram(binCount, sumR, sumG, sumB, maxColors)
        }

        private fun buildFromHistogram(
            binCount: IntArray,
            sumR: LongArray,
            sumG: LongArray,
            sumB: LongArray,
            maxColors: Int,
        ): MedianCutPalette {
            var activeCount = 0
            for (b in 0 until HISTOGRAM_BINS) {
                if (binCount[b] > 0) activeCount++
            }
            require(activeCount > 0) { "Histogram contains no colors" }

            val binR = IntArray(activeCount)
            val binG = IntArray(activeCount)
            val binB = IntArray(activeCount)
            val binWeight = IntArray(activeCount)
            var cursor = 0
            for (b in 0 until HISTOGRAM_BINS) {
                val cnt = binCount[b]
                if (cnt > 0) {
                    binR[cursor] = (sumR[b] / cnt).toInt().coerceIn(0, 255)
                    binG[cursor] = (sumG[b] / cnt).toInt().coerceIn(0, 255)
                    binB[cursor] = (sumB[b] / cnt).toInt().coerceIn(0, 255)
                    binWeight[cursor] = cnt
                    cursor++
                }
            }

            val paletteRgb = ByteArray(PALETTE_BYTE_SIZE)
            if (activeCount <= maxColors) {
                var out = 0
                for (i in 0 until activeCount) {
                    paletteRgb[out++] = binR[i].toByte()
                    paletteRgb[out++] = binG[i].toByte()
                    paletteRgb[out++] = binB[i].toByte()
                }
                return MedianCutPalette(paletteRgb, activeCount)
            }

            val order = IntArray(activeCount) { it }
            val boxes = ArrayList<ColorBox>(maxColors)
            boxes.add(createBox(order, 0, activeCount, binR, binG, binB, binWeight))

            while (boxes.size < maxColors) {
                var bestBoxIdx = -1
                var bestRange = -1
                var bestWeight = -1L
                for (i in boxes.indices) {
                    val box = boxes[i]
                    if (box.end - box.start > 1) {
                        val range = box.maxRange
                        if (range > bestRange || (range == bestRange && box.totalWeight > bestWeight)) {
                            bestRange = range
                            bestWeight = box.totalWeight
                            bestBoxIdx = i
                        }
                    }
                }
                if (bestBoxIdx < 0 || bestRange <= 0) break

                val box = boxes[bestBoxIdx]
                val channelValues = when (box.widestChannel) {
                    0 -> binR
                    1 -> binG
                    else -> binB
                }
                sortSliceByChannel(order, box.start, box.end - 1, channelValues)

                val halfWeight = box.totalWeight / 2L
                var accWeight = 0L
                var split = box.start + 1
                for (pos in box.start until box.end - 1) {
                    accWeight += binWeight[order[pos]].toLong()
                    split = pos + 1
                    if (accWeight >= halfWeight) break
                }

                boxes[bestBoxIdx] = createBox(order, box.start, split, binR, binG, binB, binWeight)
                boxes.add(createBox(order, split, box.end, binR, binG, binB, binWeight))
            }

            var out = 0
            for (box in boxes) {
                var sr = 0L
                var sg = 0L
                var sb = 0L
                var sw = 0L
                for (pos in box.start until box.end) {
                    val bIdx = order[pos]
                    val w = binWeight[bIdx].toLong()
                    sr += binR[bIdx].toLong() * w
                    sg += binG[bIdx].toLong() * w
                    sb += binB[bIdx].toLong() * w
                    sw += w
                }
                val denom = max(1L, sw)
                paletteRgb[out++] = ((sr + denom / 2L) / denom).toInt().coerceIn(0, 255).toByte()
                paletteRgb[out++] = ((sg + denom / 2L) / denom).toInt().coerceIn(0, 255).toByte()
                paletteRgb[out++] = ((sb + denom / 2L) / denom).toInt().coerceIn(0, 255).toByte()
            }
            return MedianCutPalette(paletteRgb, boxes.size)
        }

        private fun createBox(
            order: IntArray,
            start: Int,
            end: Int,
            binR: IntArray,
            binG: IntArray,
            binB: IntArray,
            binWeight: IntArray,
        ): ColorBox {
            var minR = 255
            var maxR = 0
            var minG = 255
            var maxG = 0
            var minB = 255
            var maxB = 0
            var totalWeight = 0L
            for (pos in start until end) {
                val bIdx = order[pos]
                val r = binR[bIdx]
                val g = binG[bIdx]
                val b = binB[bIdx]
                minR = min(minR, r)
                maxR = max(maxR, r)
                minG = min(minG, g)
                maxG = max(maxG, g)
                minB = min(minB, b)
                maxB = max(maxB, b)
                totalWeight += binWeight[bIdx].toLong()
            }
            val rRange = maxR - minR
            val gRange = maxG - minG
            val bRange = maxB - minB
            val widestChannel: Int
            val maxRange: Int
            if (rRange >= gRange && rRange >= bRange) {
                widestChannel = 0
                maxRange = rRange
            } else if (gRange >= rRange && gRange >= bRange) {
                widestChannel = 1
                maxRange = gRange
            } else {
                widestChannel = 2
                maxRange = bRange
            }
            return ColorBox(
                start = start,
                end = end,
                totalWeight = totalWeight,
                maxRange = maxRange,
                widestChannel = widestChannel,
            )
        }

        private fun sortSliceByChannel(
            order: IntArray,
            low: Int,
            high: Int,
            channel: IntArray,
        ) {
            if (low >= high) return
            var i = low
            var j = high
            val pivot = channel[order[(low + high) ushr 1]]
            while (i <= j) {
                while (channel[order[i]] < pivot) i++
                while (channel[order[j]] > pivot) j--
                if (i <= j) {
                    val tmp = order[i]
                    order[i] = order[j]
                    order[j] = tmp
                    i++
                    j--
                }
            }
            if (low < j) sortSliceByChannel(order, low, j, channel)
            if (i < high) sortSliceByChannel(order, i, high, channel)
        }

        private class ColorBox(
            val start: Int,
            val end: Int,
            val totalWeight: Long,
            val maxRange: Int,
            val widestChannel: Int,
        )
    }
}
