package io.github.sor2171.hatsunemify.platform

import io.github.sor2171.hatsunemify.gpu.VoronoiRenderConfig
import io.github.sor2171.hatsunemify.gpu.createBestVoronoiRenderer
import io.github.sor2171.hatsunemify.gpu.createGpuDispatcher
import io.github.sor2171.hatsunemify.resources.DefaultAssets
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GifExporterJvmTest {

    @Test
    fun exportMorphGifProducesValidAnimatedGifViaRenderer() = runBlocking {
        val preset = DefaultAssets.loadBuiltInPreset("wisetree")
        val gpuDispatcher = createGpuDispatcher()
        val renderer = withContext(gpuDispatcher) {
            createBestVoronoiRenderer(VoronoiRenderConfig(width = 512, height = 512, stagingBufferCount = 2))
        }
        assertNotNull(renderer, "Expected WebGPU renderer on Desktop JVM")

        renderer.use { active ->
            withContext(gpuDispatcher) {
                val cellCount = preset.inner.width * preset.inner.height
                val colors = FloatArray(cellCount * 4)
                val rgb = preset.inner.sourceImg
                var s = 0
                var d = 0
                for (i in 0 until cellCount) {
                    colors[d++] = (rgb[s++].toInt() and 0xFF) / 255f
                    colors[d++] = (rgb[s++].toInt() and 0xFF) / 255f
                    colors[d++] = (rgb[s++].toInt() and 0xFF) / 255f
                    colors[d++] = 1f
                }
                active.uploadColors(colors, cellCount)
            }

            val config = GifExportConfig(
                width = 384,
                height = 384,
                totalFrames = 6,
                stepsPerFrame = 10,
            )
            var lastProgress = 0
            val gifBytes = exportMorphGif(
                preset = preset,
                reversed = false,
                renderer = active,
                gpuDispatcher = gpuDispatcher,
                config = config,
                onProgress = { current, total ->
                    assertEquals(6, total)
                    lastProgress = current
                },
            )

            assertEquals(6, lastProgress)
            assertEquals("GIF89a", gifBytes.decodeToString(0, 6))
            assertEquals(0x3B.toByte(), gifBytes.last())

            val reader = ImageIO.getImageReadersByFormatName("gif").next()
            ByteArrayInputStream(gifBytes).use { bais ->
                ImageIO.createImageInputStream(bais).use { iis ->
                    reader.setInput(iis, false)
                    assertEquals(6, reader.getNumImages(true))
                    val first = reader.read(0)
                    val last = reader.read(5)
                    assertEquals(384, first.width)
                    assertEquals(384, first.height)
                    assertEquals(384, last.width)
                    assertEquals(384, last.height)
                    assertTrue(gifBytes.size > 1024)
                }
            }
            reader.dispose()
        }
    }
}
