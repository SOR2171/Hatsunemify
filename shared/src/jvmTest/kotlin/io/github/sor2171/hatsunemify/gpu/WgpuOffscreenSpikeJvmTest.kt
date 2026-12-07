package io.github.sor2171.hatsunemify.gpu

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertNotNull

class WgpuOffscreenSpikeJvmTest {

    @Test
    fun offscreenClearAndReadbackProducesMikuTeal() = runBlocking {
        val pixels = WgpuOffscreenSpike.runClearAndReadback()
        assertNotNull(pixels, "Expected non-null offscreen WebGPU readback on Desktop JVM")
        assertMikuClearPixels(pixels)
    }
}
