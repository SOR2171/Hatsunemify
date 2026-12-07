package io.github.sor2171.hatsunemify.gpu

import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WebGl2VoronoiRendererTest {

    private fun assertPixelRgbaNear(
        rgba: ByteArray,
        width: Int,
        x: Int,
        y: Int,
        r: Int,
        g: Int,
        b: Int,
        a: Int = 255,
    ) {
        val offset = (y * width + x) * 4
        val ar = rgba[offset].toInt() and 0xFF
        val ag = rgba[offset + 1].toInt() and 0xFF
        val ab = rgba[offset + 2].toInt() and 0xFF
        val aa = rgba[offset + 3].toInt() and 0xFF
        assertTrue(
            abs(ar - r) <= 2 && abs(ag - g) <= 2 && abs(ab - b) <= 2 && abs(aa - a) <= 2,
            "Pixel ($x,$y) expected ($r,$g,$b,$a) but got ($ar,$ag,$ab,$aa)",
        )
    }

    @Test
    fun webGl2FourQuadrantVoronoiMatchesExpectedColorsIfAvailable() = runTest {
        val config = VoronoiRenderConfig(width = 64, height = 64, stagingBufferCount = 2)
        val renderer = WebGl2VoronoiRenderer.create(config)
        if (renderer == null) {
            println("Skipping WebGl2VoronoiRendererTest: WebGL2 context unavailable in headless browser")
            return@runTest
        }
        renderer.use { active ->
            val colors = floatArrayOf(
                1f, 0f, 0f, 1f,
                0f, 1f, 0f, 1f,
                0f, 0f, 1f, 1f,
                57f / 255f, 197f / 255f, 187f / 255f, 1f,
            )
            val positions = floatArrayOf(
                256f, 256f,
                768f, 256f,
                256f, 768f,
                768f, 768f,
            )
            active.uploadColors(colors, seedCount = 4)

            val rgba = ByteArray(config.totalBytes)
            val metrics = active.renderFrameToRgba(
                positions = positions,
                logicalSize = 1024,
                destination = rgba,
            )
            assertEquals("WebGL2", active.backendName)
            assertEquals(0L, metrics.droppedReadbackFrames)

            assertPixelRgbaNear(rgba, config.width, x = 16, y = 16, r = 255, g = 0, b = 0)
            assertPixelRgbaNear(rgba, config.width, x = 1, y = 1, r = 255, g = 0, b = 0)

            assertPixelRgbaNear(rgba, config.width, x = 48, y = 16, r = 0, g = 255, b = 0)
            assertPixelRgbaNear(rgba, config.width, x = 62, y = 1, r = 0, g = 255, b = 0)

            assertPixelRgbaNear(rgba, config.width, x = 16, y = 48, r = 0, g = 0, b = 255)
            assertPixelRgbaNear(rgba, config.width, x = 1, y = 62, r = 0, g = 0, b = 255)

            assertPixelRgbaNear(rgba, config.width, x = 48, y = 48, r = 57, g = 197, b = 187)
            assertPixelRgbaNear(rgba, config.width, x = 62, y = 62, r = 57, g = 197, b = 187)
        }
    }
}
