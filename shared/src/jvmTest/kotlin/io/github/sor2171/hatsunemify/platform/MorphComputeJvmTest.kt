package io.github.sor2171.hatsunemify.platform

import io.github.sor2171.hatsunemify.algo.ProgressMessage
import io.github.sor2171.hatsunemify.model.Algorithm
import io.github.sor2171.hatsunemify.model.GenerationSettings
import io.github.sor2171.hatsunemify.model.ResolvedImages
import io.github.sor2171.hatsunemify.model.RgbImage
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MorphComputeJvmTest {

    private fun sampleResolved(sidelen: Int): ResolvedImages {
        val n = sidelen * sidelen
        val src = ByteArray(n * 3) { i -> ((i * 17) % 256).toByte() }
        val tgt = ByteArray(n * 3) { i -> ((255 - (i * 13) % 256)).toByte() }
        val weights = IntArray(n) { 255 }
        return ResolvedImages(
            source = RgbImage(sidelen, sidelen, src),
            target = RgbImage(sidelen, sidelen, tgt),
            weights = weights,
        )
    }

    @Test
    fun computeMorphFlowEmitsProgressPreviewAndDone() = runBlocking {
        val sidelen = 16
        val resolved = sampleResolved(sidelen)
        val settings = GenerationSettings(
            id = "test-16",
            name = "Sample 16",
            proximityImportance = 13L,
            algorithm = Algorithm.GENETIC,
            sidelen = sidelen,
        )

        var sawProgress = false
        var sawPreview = false
        var doneResult: ProgressMessage.Done? = null

        computeMorphFlow(resolved, settings).collect { msg ->
            when (msg) {
                is ProgressMessage.Progress -> sawProgress = true
                is ProgressMessage.Preview -> {
                    sawPreview = true
                    assertEquals(sidelen, msg.width)
                    assertEquals(sidelen, msg.height)
                }
                is ProgressMessage.Done -> doneResult = msg
                ProgressMessage.Cancelled -> Unit
            }
        }

        assertTrue(sawProgress, "Expected at least one Progress message")
        assertTrue(sawPreview, "Expected at least one Preview message")
        val done = assertNotNull(doneResult, "Expected Done message")
        assertEquals(sidelen * sidelen, done.preset.assignments.size)
        val seen = BooleanArray(sidelen * sidelen)
        for (idx in done.preset.assignments) {
            assertTrue(idx in seen.indices)
            assertTrue(!seen[idx])
            seen[idx] = true
        }
    }

    @Test
    fun computeMorphFlowSupportsCancellation() = runBlocking {
        val sidelen = 64
        val resolved = sampleResolved(sidelen)
        val settings = GenerationSettings(
            id = "cancel-64",
            name = "Cancel Test",
            proximityImportance = 13L,
            algorithm = Algorithm.GENETIC,
            sidelen = sidelen,
        )

        var doneResult: ProgressMessage.Done? = null
        val job = launch {
            computeMorphFlow(resolved, settings).collect { msg ->
                if (msg is ProgressMessage.Progress) {
                    cancel("User cancelled")
                } else if (msg is ProgressMessage.Done) {
                    doneResult = msg
                }
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertNull(doneResult)
    }
}
