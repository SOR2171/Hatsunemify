package io.github.sor2171.hatsunemify.gpu

import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class VoronoiRendererWebTest {

    @Test
    fun mutableRgbaImageBitmapReusesSingleInstanceAndUpdatesPixels() {
        verifyMutableRgbaImageBitmapReuse()
    }

    @Test
    fun fourQuadrantVoronoiRunsWhenWebGpuAvailable() = runTest {
        val ran64 = verifyFourQuadrantVoronoi(64, 64)
        val ran512 = verifyFourQuadrantVoronoi(512, 512)
        if (!ran64 || !ran512) {
            println("VoronoiRendererWebTest: WebGPU (navigator.gpu) unavailable in headless browser test environment; skipped GPU assertions.")
        }
    }
}
