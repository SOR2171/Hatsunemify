package io.github.sor2171.hatsunemify

import io.github.sor2171.hatsunemify.resources.DefaultAssets
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DefaultResourcesJvmTest {

    @Test
    fun bundledMikuTargetWeightsAndPresetsAreValid() = runBlocking {
        val target = DefaultAssets.loadDefaultTarget()
        assertEquals(256, target.width)
        assertEquals(256, target.height)

        val weights = DefaultAssets.loadDefaultWeights()
        assertEquals(256, weights.width)
        assertEquals(256, weights.height)
        val minW = weights.weights.minOf { it.toInt() and 0xFF }
        val maxW = weights.weights.maxOf { it.toInt() and 0xFF }
        assertTrue(minW < 50, "Expected dark background weights, got min=$minW")
        assertEquals(255, maxW)

        val presets = DefaultAssets.loadAllBuiltInPresets()
        assertEquals(5, presets.size)
        for (preset in presets) {
            assertEquals(128, preset.inner.width)
            assertEquals(128, preset.inner.height)
            assertEquals(128 * 128, preset.assignments.size)
            val seen = BooleanArray(128 * 128)
            for (idx in preset.assignments) {
                assertTrue(idx in 0 until 128 * 128, "Out-of-range assignment $idx in ${preset.inner.name}")
                assertTrue(!seen[idx], "Duplicate assignment $idx in ${preset.inner.name}")
                seen[idx] = true
            }
        }
    }
}
