package io.github.sor2171.hatsunemify.gif

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GifEncoderTest {

    @Test
    fun medianCutPaletteExactForSmallColorSet() {
        val rgba = floatArrayOf(
            1f, 0f, 0f, 1f,
            0f, 1f, 0f, 1f,
            0f, 0f, 1f, 1f,
            57f / 255f, 197f / 255f, 187f / 255f, 1f,
        )
        val palette = MedianCutPalette.fromRgbaFloats(rgba, seedCount = 4)
        assertEquals(4, palette.colorCount)
        assertEquals(768, palette.paletteRgb.size)

        val redIdx = palette.indexOf(255, 0, 0)
        val greenIdx = palette.indexOf(0, 255, 0)
        val blueIdx = palette.indexOf(0, 0, 255)
        val mikuIdx = palette.indexOf(57, 197, 187)

        assertEquals(4, setOf(redIdx, greenIdx, blueIdx, mikuIdx).size)
        assertEquals(redIdx, palette.indexOf(254, 1, 1))
        assertEquals(mikuIdx, palette.indexOf(56, 196, 186))
    }

    @Test
    fun medianCutPaletteReducesManyColorsTo256() {
        val rgb = ByteArray(256 * 256 * 3)
        var out = 0
        for (y in 0 until 256) {
            for (x in 0 until 256) {
                rgb[out++] = x.toByte()
                rgb[out++] = y.toByte()
                rgb[out++] = ((x xor y) and 0xFF).toByte()
            }
        }
        val palette = MedianCutPalette.fromRgbBytes(rgb, maxColors = 256)
        assertEquals(256, palette.colorCount)
        val mapped = palette.indexOf(200, 100, 150)
        assertTrue(mapped in 0 until 256)
    }

    @Test
    fun quantizeRgbaNearestDownsamplesCorrectly() {
        val rgba = floatArrayOf(
            1f, 0f, 0f, 1f,
            0f, 1f, 0f, 1f,
            0f, 0f, 1f, 1f,
            1f, 1f, 0f, 1f,
        )
        val palette = MedianCutPalette.fromRgbaFloats(rgba, seedCount = 4)

        val srcW = 512
        val srcH = 512
        val srcRgba = ByteArray(srcW * srcH * 4)
        for (y in 0 until srcH) {
            for (x in 0 until srcW) {
                val off = (y * srcW + x) * 4
                val top = y < srcH / 2
                val left = x < srcW / 2
                when {
                    top && left -> {
                        srcRgba[off] = 255.toByte()
                    }
                    top && !left -> {
                        srcRgba[off + 1] = 255.toByte()
                    }
                    !top && left -> {
                        srcRgba[off + 2] = 255.toByte()
                    }
                    else -> {
                        srcRgba[off] = 255.toByte()
                        srcRgba[off + 1] = 255.toByte()
                    }
                }
                srcRgba[off + 3] = 255.toByte()
            }
        }

        val dstW = 384
        val dstH = 384
        val indexed = ByteArray(dstW * dstH)
        palette.quantizeRgbaNearest(srcRgba, srcW, srcH, dstW, dstH, indexed)

        val redIdx = palette.indexOf(255, 0, 0).toByte()
        val greenIdx = palette.indexOf(0, 255, 0).toByte()
        val blueIdx = palette.indexOf(0, 0, 255).toByte()
        val yellowIdx = palette.indexOf(255, 255, 0).toByte()

        assertEquals(redIdx, indexed[0])
        assertEquals(greenIdx, indexed[dstW - 1])
        assertEquals(blueIdx, indexed[(dstH - 1) * dstW])
        assertEquals(yellowIdx, indexed[dstH * dstW - 1])
    }

    @Test
    fun gifEncoderWritesHeaderNetscapeTrailerAndResetsLzwTable() {
        val rgb = ByteArray(256 * 3)
        for (i in 0 until 256) {
            rgb[i * 3] = i.toByte()
            rgb[i * 3 + 1] = ((i * 5) and 0xFF).toByte()
            rgb[i * 3 + 2] = ((255 - i) and 0xFF).toByte()
        }
        val palette = MedianCutPalette.fromRgbBytes(rgb, maxColors = 256)

        val width = 384
        val height = 384
        val encoder = GifEncoder(width, height, palette.paletteRgb, loopCount = 0)
        val initialSize = encoder.currentByteSize
        assertTrue(initialSize > 780)

        // Frame 1: solid
        val frame1 = ByteArray(width * height) { 0 }
        encoder.addFrame(frame1, delayCentiseconds = 10)
        val afterFrame1 = encoder.currentByteSize
        assertTrue(afterFrame1 > initialSize)

        // Frame 2: high-entropy pseudo-random pattern that forces multiple 4096-entry LZW resets
        val frame2 = ByteArray(width * height)
        var state = 0x12345678
        for (i in frame2.indices) {
            state = state * 1664525 + 1013904223
            frame2[i] = ((state ushr 24) and 0xFF).toByte()
        }
        encoder.addFrame(frame2, delayCentiseconds = 8)
        assertTrue(encoder.currentByteSize > afterFrame1)

        val gifBytes = encoder.finish()
        assertEquals("GIF89a", gifBytes.decodeToString(0, 6))
        assertEquals(0x3B.toByte(), gifBytes.last())
        assertTrue(gifBytes.decodeToString(0, gifBytes.size).contains("NETSCAPE2.0"))
    }
}
