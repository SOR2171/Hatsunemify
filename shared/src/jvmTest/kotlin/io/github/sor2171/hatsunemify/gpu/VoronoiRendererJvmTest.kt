package io.github.sor2171.hatsunemify.gpu

import io.github.sor2171.hatsunemify.resources.DefaultAssets
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

class VoronoiRendererJvmTest {

    @Test
    fun fourQuadrantVoronoiEvenAndOddPassesMatchExpectedColors() = runBlocking {
        assertTrue(verifyFourQuadrantVoronoi(64, 64), "Expected WebGPU adapter on Desktop JVM")
        assertTrue(verifyFourQuadrantVoronoi(512, 512), "Expected WebGPU adapter on Desktop JVM")
    }

    @Test
    fun morphSimAnimationRendersDistinctFramesAndLogsReadbackBenchmark() = runBlocking {
        val preset = DefaultAssets.loadBuiltInPreset("wisetree")
        assertTrue(
            verifyMorphSimMotionAndBenchmark(preset = preset, frames = 20, platformLabel = "DesktopJVM"),
            "Expected WebGPU adapter on Desktop JVM",
        )
    }

    @Test
    fun mutableRgbaImageBitmapReusesSingleInstanceAndUpdatesPixels() {
        verifyMutableRgbaImageBitmapReuse()
    }
}
