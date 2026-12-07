package io.github.sor2171.hatsunemify.gpu

import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class WgpuOffscreenSpikeWebTest {

    @Test
    fun offscreenClearAndReadbackRunsWhenWebGpuAvailable() = runTest {
        val pixels = WgpuOffscreenSpike.runClearAndReadback()
        if (pixels == null) {
            println("WgpuOffscreenSpikeWebTest: WebGPU (navigator.gpu) unavailable in headless browser test environment; skipped pixel assertion.")
            return@runTest
        }
        assertMikuClearPixels(pixels)
    }
}
