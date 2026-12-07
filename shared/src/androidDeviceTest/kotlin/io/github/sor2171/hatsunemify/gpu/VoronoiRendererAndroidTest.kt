package io.github.sor2171.hatsunemify.gpu

import io.github.sor2171.hatsunemify.resources.DefaultAssets
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

class VoronoiRendererAndroidTest {

    @Test
    fun fourQuadrantVoronoiEvenAndOddPassesMatchExpectedColors() = runBlocking {
        assertTrue(verifyFourQuadrantVoronoi(64, 64), "Expected WebGPU adapter on Android")
        assertTrue(verifyFourQuadrantVoronoi(512, 512), "Expected WebGPU adapter on Android")
    }

    @Test
    fun morphSimAnimationRendersDistinctFramesAndLogsReadbackBenchmark() = runBlocking {
        val preset = runCatching { DefaultAssets.loadBuiltInPreset("wisetree") }
            .getOrElse { createSyntheticPreset(128) }
        assertTrue(
            verifyMorphSimMotionAndBenchmark(preset = preset, frames = 20, platformLabel = "Android"),
            "Expected WebGPU adapter on Android",
        )
    }

    @Test
    fun mutableRgbaImageBitmapReusesSingleInstanceAndUpdatesPixels() {
        verifyMutableRgbaImageBitmapReuse()
    }
}
