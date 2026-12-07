package io.github.sor2171.hatsunemify.model

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class MorphModelsTest {

    @Test
    fun customTargetDefaultsToUniform255WeightsAndSupportsOptionalWeights() {
        val defaultTarget = RgbImage(2, 2, ByteArray(12) { 10 })
        val defaultWeights = WeightMap(2, 2, byteArrayOf(1, 2, 3, 4))
        val customTarget = RgbImage(2, 2, ByteArray(12) { 80 })

        val defaultSettings = GenerationSettings(id = "1", name = "default", sidelen = 2)
        val (_, resolvedDefaultW) = defaultSettings.resolveTargetAndWeights(defaultTarget, defaultWeights)
        assertContentEquals(intArrayOf(1, 2, 3, 4), resolvedDefaultW)

        val customUniformSettings = GenerationSettings(
            id = "2",
            name = "custom-uniform",
            sidelen = 2,
            customTarget = customTarget,
        )
        val (resolvedTarget, resolvedUniformW) = customUniformSettings.resolveTargetAndWeights(
            defaultTarget,
            defaultWeights,
        )
        assertEquals(80, resolvedTarget.rgb[0].toInt() and 0xFF)
        assertContentEquals(intArrayOf(255, 255, 255, 255), resolvedUniformW)

        val optionalWeights = WeightMap(2, 2, byteArrayOf(50, 100, 150.toByte(), 200.toByte()))
        val customWeightedSettings = customUniformSettings.copy(customTargetWeights = optionalWeights)
        val (_, resolvedCustomW) = customWeightedSettings.resolveTargetAndWeights(
            defaultTarget,
            defaultWeights,
        )
        assertContentEquals(intArrayOf(50, 100, 150, 200), resolvedCustomW)
    }

    @Test
    fun cropScaleCropsSquareRegionWithZoomAndOffset() {
        // 4x2 image: left half red (10,0,0), right half blue (0,0,20)
        val rgb = ByteArray(4 * 2 * 3)
        for (y in 0 until 2) {
            for (x in 0 until 4) {
                val i = (y * 4 + x) * 3
                if (x < 2) rgb[i] = 10 else rgb[i + 2] = 20
            }
        }
        val img = RgbImage(4, 2, rgb)

        val left = CropScale(x = -1f, y = 0f, scale = 1f).apply(img, 2)
        assertEquals(10, left.rgb[0].toInt() and 0xFF)
        assertEquals(0, left.rgb[2].toInt() and 0xFF)

        val right = CropScale(x = 1f, y = 0f, scale = 1f).apply(img, 2)
        assertEquals(0, right.rgb[0].toInt() and 0xFF)
        assertEquals(20, right.rgb[2].toInt() and 0xFF)
    }
}
