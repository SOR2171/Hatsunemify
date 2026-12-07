package io.github.sor2171.hatsunemify.platform

import hatsunemify.shared.generated.resources.Res
import io.github.sor2171.hatsunemify.resources.DefaultAssets
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class ImageDecoderJvmTest {

    @Test
    fun decodesAndDownscalesTargetPngToMaxDimension64() = runBlocking {
        val bytes = Res.readBytes(DefaultAssets.TARGET_256_PATH)
        val scaled = decodeAndScaleImage(bytes, maxDimension = 64)
        assertEquals(64, scaled.width)
        assertEquals(64, scaled.height)
        assertEquals(64 * 64 * 3, scaled.rgb.size)
    }
}
