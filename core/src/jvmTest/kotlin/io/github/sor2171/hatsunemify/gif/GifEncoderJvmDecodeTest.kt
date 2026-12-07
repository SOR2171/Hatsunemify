package io.github.sor2171.hatsunemify.gif

import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GifEncoderJvmDecodeTest {

    @Test
    fun imageIoDecodesMultiFrameHighEntropyGifAccurately() {
        val paletteRgba = FloatArray(256 * 4)
        for (i in 0 until 256) {
            paletteRgba[i * 4] = i / 255f
            paletteRgba[i * 4 + 1] = ((i * 7) and 0xFF) / 255f
            paletteRgba[i * 4 + 2] = ((255 - i) and 0xFF) / 255f
            paletteRgba[i * 4 + 3] = 1f
        }
        val palette = MedianCutPalette.fromRgbaFloats(paletteRgba, seedCount = 256)

        val width = 384
        val height = 384
        val encoder = GifEncoder(width, height, palette.paletteRgb, loopCount = 0)

        // Frame 0: 4 quadrants
        val frame0 = ByteArray(width * height)
        val idxTL = palette.indexOf(255, 10, 0).toByte()
        val idxTR = palette.indexOf(10, 250, 50).toByte()
        val idxBL = palette.indexOf(0, 40, 255).toByte()
        val idxBR = palette.indexOf(57, 197, 187).toByte()
        for (y in 0 until height) {
            for (x in 0 until width) {
                frame0[y * width + x] = when {
                    y < height / 2 && x < width / 2 -> idxTL
                    y < height / 2 -> idxTR
                    x < width / 2 -> idxBL
                    else -> idxBR
                }
            }
        }
        encoder.addFrame(frame0, delayCentiseconds = 12)

        // Frame 1: noisy gradient that overflows the 4096-entry LZW dictionary multiple times
        val frame1 = ByteArray(width * height)
        var rng = 0x9E3779B9.toInt()
        for (i in frame1.indices) {
            rng = rng * 1664525 + 1013904223
            frame1[i] = ((rng ushr 24) and 0xFF).toByte()
        }
        encoder.addFrame(frame1, delayCentiseconds = 8)

        // Frame 2: small diagonal stripe frame
        val frame2 = ByteArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                frame2[y * width + x] = ((x + y) and 0xFF).toByte()
            }
        }
        encoder.addFrame(frame2, delayCentiseconds = 20)

        val gifBytes = encoder.finish()

        val reader = ImageIO.getImageReadersByFormatName("gif").next()
        ByteArrayInputStream(gifBytes).use { bais ->
            ImageIO.createImageInputStream(bais).use { iis ->
                reader.setInput(iis, false)
                val numImages = reader.getNumImages(true)
                assertEquals(3, numImages)

                val decoded0 = reader.read(0)
                val decoded1 = reader.read(1)
                val decoded2 = reader.read(2)

                assertEquals(width, decoded0.width)
                assertEquals(height, decoded0.height)
                assertEquals(width, decoded1.width)
                assertEquals(height, decoded1.height)
                assertEquals(width, decoded2.width)
                assertEquals(height, decoded2.height)

                assertPixelMatchesPalette(decoded0.getRGB(10, 10), palette, idxTL.toInt() and 0xFF)
                assertPixelMatchesPalette(decoded0.getRGB(width - 10, 10), palette, idxTR.toInt() and 0xFF)
                assertPixelMatchesPalette(decoded0.getRGB(10, height - 10), palette, idxBL.toInt() and 0xFF)
                assertPixelMatchesPalette(decoded0.getRGB(width - 10, height - 10), palette, idxBR.toInt() and 0xFF)

                // Verify noisy frame decoded pixel-for-pixel across sampled coordinates
                for (y in 0 until height step 19) {
                    for (x in 0 until width step 23) {
                        val expectedIdx = frame1[y * width + x].toInt() and 0xFF
                        assertPixelMatchesPalette(decoded1.getRGB(x, y), palette, expectedIdx)
                    }
                }

                for (y in 0 until height step 29) {
                    for (x in 0 until width step 31) {
                        val expectedIdx = frame2[y * width + x].toInt() and 0xFF
                        assertPixelMatchesPalette(decoded2.getRGB(x, y), palette, expectedIdx)
                    }
                }
            }
            reader.dispose()
        }
    }

    @Test
    fun imageIoDecodesExactCodeWidthBoundaryFrames() {
        val rgb = ByteArray(256 * 3)
        for (i in 0 until 256) {
            rgb[i * 3] = i.toByte()
            rgb[i * 3 + 1] = i.toByte()
            rgb[i * 3 + 2] = i.toByte()
        }
        val palette = MedianCutPalette.fromRgbBytes(rgb, maxColors = 256)

        // Sweep widths around the 9->10 bit LZW code-width transition (~253..260 unique pairs)
        for (len in 252..265) {
            val encoder = GifEncoder(len, 1, palette.paletteRgb, loopCount = 0)
            val pixels = ByteArray(len) { idx -> (idx and 0xFF).toByte() }
            encoder.addFrame(pixels, delayCentiseconds = 10)
            val gifBytes = encoder.finish()

            val reader = ImageIO.getImageReadersByFormatName("gif").next()
            ByteArrayInputStream(gifBytes).use { bais ->
                ImageIO.createImageInputStream(bais).use { iis ->
                    reader.setInput(iis, false)
                    assertEquals(1, reader.getNumImages(true))
                    val img = reader.read(0)
                    assertEquals(len, img.width)
                    for (x in 0 until len) {
                        val expectedIdx = pixels[x].toInt() and 0xFF
                        assertPixelMatchesPalette(img.getRGB(x, 0), palette, expectedIdx)
                    }
                }
            }
            reader.dispose()
        }
    }

    private fun assertPixelMatchesPalette(argb: Int, palette: MedianCutPalette, index: Int) {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val base = index * 3
        val pr = palette.paletteRgb[base].toInt() and 0xFF
        val pg = palette.paletteRgb[base + 1].toInt() and 0xFF
        val pb = palette.paletteRgb[base + 2].toInt() and 0xFF
        assertTrue(r == pr && g == pg && b == pb, "Expected ($pr,$pg,$pb) at index $index, got ($r,$g,$b)")
    }
}
