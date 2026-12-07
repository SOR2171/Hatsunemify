package io.github.sor2171.hatsunemify.gpu

import androidx.compose.ui.graphics.toPixelMap
import io.github.sor2171.hatsunemify.model.Preset
import io.github.sor2171.hatsunemify.model.UnprocessedPreset
import io.github.sor2171.hatsunemify.sim.MorphSim
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal suspend fun verifyFourQuadrantVoronoi(width: Int, height: Int): Boolean {
    val config = VoronoiRenderConfig(width = width, height = height, stagingBufferCount = 2)
    val renderer = createWgpuVoronoiRenderer(config) ?: return false
    renderer.use { active ->
        val colors = floatArrayOf(
            1f, 0f, 0f, 1f,
            0f, 1f, 0f, 1f,
            0f, 0f, 1f, 1f,
            57f / 255f, 197f / 255f, 187f / 255f, 1f,
        )
        val positions = floatArrayOf(
            256f, 256f,
            768f, 256f,
            256f, 768f,
            768f, 768f,
        )
        active.uploadColors(colors, seedCount = 4)

        val rgba = ByteArray(config.totalBytes)
        val metrics = active.renderFrameToRgba(
            positions = positions,
            logicalSize = 1024,
            destination = rgba,
        )
        assertEquals(0L, metrics.droppedReadbackFrames)

        // Check quadrant centers and outer corners to ensure full JFA propagation
        assertRgbaNear(rgba, width, x = width / 4, y = height / 4, r = 255, g = 0, b = 0)
        assertRgbaNear(rgba, width, x = 1, y = 1, r = 255, g = 0, b = 0)

        assertRgbaNear(rgba, width, x = (width * 3) / 4, y = height / 4, r = 0, g = 255, b = 0)
        assertRgbaNear(rgba, width, x = width - 2, y = 1, r = 0, g = 255, b = 0)

        assertRgbaNear(rgba, width, x = width / 4, y = (height * 3) / 4, r = 0, g = 0, b = 255)
        assertRgbaNear(rgba, width, x = 1, y = height - 2, r = 0, g = 0, b = 255)

        assertRgbaNear(rgba, width, x = (width * 3) / 4, y = (height * 3) / 4, r = 57, g = 197, b = 187)
        assertRgbaNear(rgba, width, x = width - 2, y = height - 2, r = 57, g = 197, b = 187)
    }
    return true
}

internal suspend fun verifyMorphSimMotionAndBenchmark(
    preset: Preset,
    frames: Int = 20,
    platformLabel: String,
): Boolean {
    val config = VoronoiRenderConfig(width = 512, height = 512, stagingBufferCount = 2)
    val renderer = createWgpuVoronoiRenderer(config) ?: return false
    renderer.use { active ->
        val sim = MorphSim.fromPreset(preset)
        active.uploadColors(sim.colors, sim.cellCount)

        val firstFrame = ByteArray(config.totalBytes)
        val currentFrame = ByteArray(config.totalBytes)
        active.renderFrameToRgba(sim.positions, sim.logicalSize, firstFrame)

        // Advance past the initial cubic-ramp startup (age 0..70) so particles reach visible velocity.
        repeat(70) { sim.update() }

        val totalTimes = DoubleArray(frames)
        val readbackTimes = DoubleArray(frames)
        for (frame in 0 until frames) {
            sim.update()
            val metrics = active.renderFrameToRgba(sim.positions, sim.logicalSize, currentFrame)
            totalTimes[frame] = metrics.renderAndReadbackMs
            readbackTimes[frame] = metrics.readbackOnlyMs
        }

        assertEquals(0L, active.droppedReadbackFrames)

        var diffBytes = 0
        for (i in firstFrame.indices step 16) {
            if (firstFrame[i] != currentFrame[i] ||
                firstFrame[i + 1] != currentFrame[i + 1] ||
                firstFrame[i + 2] != currentFrame[i + 2]
            ) {
                diffBytes++
            }
        }
        assertTrue(diffBytes > 50, "Expected MorphSim motion to produce visible frame change, got diffBytes=$diffBytes")

        val sortedTotal = totalTimes.sorted()
        val sortedReadback = readbackTimes.sorted()
        val avgTotal = totalTimes.average()
        val avgReadback = readbackTimes.average()
        val medianTotal = sortedTotal[sortedTotal.size / 2]
        val medianReadback = sortedReadback[sortedReadback.size / 2]

        println(
            "[$platformLabel] 512x512 Voronoi JFA ($frames frames): " +
                "avgTotal=${roundTenths(avgTotal)}ms (median=${roundTenths(medianTotal)}ms), " +
                "avgReadback=${roundTenths(avgReadback)}ms (median=${roundTenths(medianReadback)}ms)",
        )
    }
    return true
}

internal fun verifyMutableRgbaImageBitmapReuse() {
    val bitmap = MutableRgbaImageBitmap(64, 64)
    bitmap.use { reusable ->
        val initialRef = reusable.imageBitmap
        val rgba = ByteArray(64 * 64 * 4)

        fillSolidRgba(rgba, 57, 197, 187, 255)
        reusable.updateFromRgba(rgba)
        assertSame(initialRef, reusable.imageBitmap)
        val firstMap = reusable.imageBitmap.toPixelMap()
        assertArgb(firstMap.buffer[0], 57, 197, 187, 255)
        assertArgb(firstMap.buffer[63 * firstMap.stride + 63], 57, 197, 187, 255)

        fillSolidRgba(rgba, 220, 40, 90, 255)
        reusable.updateFromRgba(rgba)
        assertSame(initialRef, reusable.imageBitmap)
        val secondMap = reusable.imageBitmap.toPixelMap()
        assertArgb(secondMap.buffer[0], 220, 40, 90, 255)
        assertArgb(secondMap.buffer[63 * secondMap.stride + 63], 220, 40, 90, 255)
    }
}

internal fun createSyntheticPreset(gridSize: Int = 128): Preset {
    val count = gridSize * gridSize
    val sourceRgb = ByteArray(count * 3)
    for (y in 0 until gridSize) {
        for (x in 0 until gridSize) {
            val idx = (y * gridSize + x) * 3
            sourceRgb[idx] = ((x * 255) / gridSize).toByte()
            sourceRgb[idx + 1] = ((y * 255) / gridSize).toByte()
            sourceRgb[idx + 2] = 180.toByte()
        }
    }
    val assignments = IntArray(count) { i -> count - 1 - i }
    return Preset(
        inner = UnprocessedPreset(
            name = "synthetic",
            width = gridSize,
            height = gridSize,
            sourceImg = sourceRgb,
        ),
        assignments = assignments,
    )
}

private fun fillSolidRgba(buffer: ByteArray, r: Int, g: Int, b: Int, a: Int) {
    var i = 0
    while (i < buffer.size) {
        buffer[i] = r.toByte()
        buffer[i + 1] = g.toByte()
        buffer[i + 2] = b.toByte()
        buffer[i + 3] = a.toByte()
        i += 4
    }
}

private fun assertArgb(argb: Int, expectedR: Int, expectedG: Int, expectedB: Int, expectedA: Int) {
    val a = (argb ushr 24) and 0xFF
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    assertTrue(abs(r - expectedR) <= 2, "Expected R~$expectedR, got $r")
    assertTrue(abs(g - expectedG) <= 2, "Expected G~$expectedG, got $g")
    assertTrue(abs(b - expectedB) <= 2, "Expected B~$expectedB, got $b")
    assertTrue(abs(a - expectedA) <= 2, "Expected A~$expectedA, got $a")
}

private fun assertRgbaNear(
    rgba: ByteArray,
    width: Int,
    x: Int,
    y: Int,
    r: Int,
    g: Int,
    b: Int,
    a: Int = 255,
) {
    val offset = (y * width + x) * 4
    val actualR = rgba[offset].toInt() and 0xFF
    val actualG = rgba[offset + 1].toInt() and 0xFF
    val actualB = rgba[offset + 2].toInt() and 0xFF
    val actualA = rgba[offset + 3].toInt() and 0xFF
    assertTrue(abs(actualR - r) <= 2, "Pixel ($x,$y) R=$actualR expected ~$r")
    assertTrue(abs(actualG - g) <= 2, "Pixel ($x,$y) G=$actualG expected ~$g")
    assertTrue(abs(actualB - b) <= 2, "Pixel ($x,$y) B=$actualB expected ~$b")
    assertTrue(abs(actualA - a) <= 2, "Pixel ($x,$y) A=$actualA expected ~$a")
}

private fun roundTenths(value: Double): String {
    val scaled = kotlin.math.round(value * 10.0).toInt()
    return "${scaled / 10}.${abs(scaled % 10)}"
}
