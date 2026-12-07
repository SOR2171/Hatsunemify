package io.github.sor2171.hatsunemify.sim

import io.github.sor2171.hatsunemify.model.Preset
import io.github.sor2171.hatsunemify.model.UnprocessedPreset
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MorphSimTest {

    @Test
    fun fromPresetInitializesPositionsColorsAndAssignments() {
        val preset = makeTestPreset(gridSize = 2, assignments = intArrayOf(3, 2, 1, 0))
        val sim = MorphSim.fromPreset(preset, logicalSize = 1024)

        assertEquals("test", sim.name)
        assertEquals(2, sim.gridSize)
        assertEquals(1024, sim.logicalSize)
        assertEquals(4, sim.cellCount)
        assertEquals(512.0f, sim.pixelSize)
        assertFalse(sim.reversed)

        // Cell 0: src (0,0) -> (256, 256), dst (1,1) -> (768, 768)
        assertEquals(256.0f, sim.positionX(0))
        assertEquals(256.0f, sim.positionY(0))
        assertEquals(256.0f, sim.srcXOf(0))
        assertEquals(256.0f, sim.srcYOf(0))
        assertEquals(768.0f, sim.dstXOf(0))
        assertEquals(768.0f, sim.dstYOf(0))
        assertEquals(0, sim.ageOf(0))

        // Unsigned high-bit color channel normalization
        assertEquals(200.0f / 255.0f, sim.colors[0], 1e-6f)
        assertEquals(1.0f, sim.colors[3], 1e-6f)
    }

    @Test
    fun singleStepPhysicsMatchesExactRustEquations() {
        val gridSize = 4
        val logicalSize = 1024
        val pixelSize = logicalSize.toFloat() / gridSize.toFloat() // 256f
        val reversedAssignments = IntArray(16) { 15 - it }
        val preset = makeTestPreset(gridSize, reversedAssignments)
        val sim = MorphSim.fromPreset(preset, logicalSize)

        // Configure wall boundary + neighbor repulsion + same-stroke (0==0) + distinct-stroke (2!=3)
        sim.setPosition(0, 50.0f, 80.0f) // inside wallSpace (121.6f)
        sim.setVelocity(0, 1.2f, -0.5f)
        sim.setAge(0, 60)

        sim.setPosition(1, 180.0f, 120.0f) // same bucket (0,0), within personalSpace (243.2f)
        sim.setVelocity(1, -2.0f, 3.0f)
        sim.setAge(1, 30)

        sim.setPosition(2, 300.0f, 300.0f) // bucket (1,1), strokeId = 0
        sim.setVelocity(2, 0.5f, 0.5f)
        sim.setAge(2, 45)

        sim.setPosition(3, 350.0f, 320.0f) // bucket (1,1), strokeId = 7 (distinct from 0)
        sim.setVelocity(3, -1.0f, 1.5f)
        sim.setAge(3, 45)
        sim.setStrokeId(3, 7)

        val expected = computeRustReferenceStep(sim, logicalSize)
        sim.update()

        for (i in 0 until sim.cellCount) {
            assertEquals(expected.posX[i], sim.positionX(i), 1e-4f, "posX mismatch at cell $i")
            assertEquals(expected.posY[i], sim.positionY(i), 1e-4f, "posY mismatch at cell $i")
            assertEquals(expected.velX[i], sim.velocityX(i), 1e-4f, "velX mismatch at cell $i")
            assertEquals(expected.velY[i], sim.velocityY(i), 1e-4f, "velY mismatch at cell $i")
            assertEquals(expected.age[i], sim.ageOf(i), "age mismatch at cell $i")
        }
        assertTrue(pixelSize == 256.0f)
    }

    @Test
    fun velocityDisplacementClampedWhileVelocityRemainsUnclamped() {
        val preset = makeTestPreset(gridSize = 2, assignments = intArrayOf(3, 2, 1, 0))
        val sim = MorphSim.fromPreset(preset, logicalSize = 1024)

        // High age produces large factor -> acceleration >> MAX_VELOCITY
        sim.setAge(0, 60_000)
        val startX = sim.positionX(0)
        val startY = sim.positionY(0)

        sim.update()

        assertTrue(sim.velocityX(0) > MorphSim.MAX_VELOCITY, "Expected internal velocity > 6.0, got ${sim.velocityX(0)}")
        assertTrue(sim.velocityY(0) > MorphSim.MAX_VELOCITY, "Expected internal velocity > 6.0, got ${sim.velocityY(0)}")
        assertEquals(startX + MorphSim.MAX_VELOCITY, sim.positionX(0), 1e-5f)
        assertEquals(startY + MorphSim.MAX_VELOCITY, sim.positionY(0), 1e-5f)
    }

    @Test
    fun coincidentParticlesProduceFinitePositionsWithoutNaN() {
        val preset = makeTestPreset(gridSize = 2, assignments = intArrayOf(0, 1, 2, 3))
        val sim = MorphSim.fromPreset(preset, logicalSize = 1024)

        // Place cell 0 and cell 1 at exact same coordinates
        sim.setPosition(0, 300.0f, 300.0f)
        sim.setPosition(1, 300.0f, 300.0f)

        sim.update()

        for (i in 0 until sim.cellCount) {
            assertTrue(sim.positionX(i).isFinite(), "Non-finite X at $i")
            assertTrue(sim.positionY(i).isFinite(), "Non-finite Y at $i")
            assertTrue(sim.velocityX(i).isFinite(), "Non-finite velX at $i")
            assertTrue(sim.velocityY(i).isFinite(), "Non-finite velY at $i")
        }
    }

    @Test
    fun logicalCoordinateDecouplingIsInvariantToRenderResolution() {
        val preset = makeTestPreset(gridSize = 4, assignments = IntArray(16) { 15 - it })
        val sim = MorphSim.fromPreset(preset, logicalSize = 1024)

        repeat(10) { sim.update() }

        val snapshotX0 = sim.positionX(0)
        val snapshotY0 = sim.positionY(0)
        val scaled512 = FloatArray(sim.positions.size)
        val scaled2048 = FloatArray(sim.positions.size)
        sim.copyScaledPositions(512, 512, scaled512)
        sim.copyScaledPositions(2048, 2048, scaled2048)

        assertEquals(snapshotX0, sim.positionX(0))
        assertEquals(snapshotY0, sim.positionY(0))
        assertEquals(snapshotX0 * 0.5f, scaled512[0], 1e-5f)
        assertEquals(snapshotY0 * 0.5f, scaled512[1], 1e-5f)
        assertEquals(snapshotX0 * 2.0f, scaled2048[0], 1e-5f)
        assertEquals(snapshotY0 * 2.0f, scaled2048[1], 1e-5f)
    }

    @Test
    fun forwardReverseSwitchAndResetPlayback() {
        val preset = makeTestPreset(gridSize = 4, assignments = IntArray(16) { 15 - it })
        val sim = MorphSim.fromPreset(preset, logicalSize = 1024)

        val initialDist = totalDistanceToTargets(sim)
        repeat(480) { sim.update() }
        val forwardDist = totalDistanceToTargets(sim)
        assertTrue(forwardDist < initialDist * 0.25f, "Particles did not converge forward: $forwardDist vs $initialDist")

        // Reverse play starts from destination positions and returns toward original sources
        sim.preparePlay(reverse = true)
        assertTrue(sim.reversed)
        assertEquals(0, sim.ageOf(0))
        assertEquals(0.0f, sim.velocityX(0))
        val reverseStartDist = totalDistanceToTargets(sim)
        repeat(480) { sim.update() }
        val reverseEndDist = totalDistanceToTargets(sim)
        assertTrue(reverseEndDist < reverseStartDist * 0.25f, "Particles did not converge in reverse: $reverseEndDist vs $reverseStartDist")

        // Reset forward reproduces exact forward trajectory
        sim.reset(reverse = false)
        assertFalse(sim.reversed)
        repeat(480) { sim.update() }
        assertEquals(forwardDist, totalDistanceToTargets(sim), 1e-3f)

        // switch() swaps src/dst, resets age, toggles reversed, and preserves current positions
        val posBeforeSwitchX = sim.positionX(5)
        val posBeforeSwitchY = sim.positionY(5)
        val srcBeforeSwitchX = sim.srcXOf(5)
        val dstBeforeSwitchX = sim.dstXOf(5)
        sim.switch()
        assertTrue(sim.reversed)
        assertEquals(0, sim.ageOf(5))
        assertEquals(posBeforeSwitchX, sim.positionX(5))
        assertEquals(posBeforeSwitchY, sim.positionY(5))
        assertEquals(dstBeforeSwitchX, sim.srcXOf(5))
        assertEquals(srcBeforeSwitchX, sim.dstXOf(5))
    }

    @Test
    fun spatialGridReuseHandlesMultiFrameSimulationWithoutErrors() {
        val gridSize = 16
        val n = gridSize * gridSize
        val assignments = IntArray(n) { (it * 7 + 13) % n }
        val preset = makeTestPreset(gridSize = gridSize, assignments = assignments)
        val sim = MorphSim.fromPreset(preset, logicalSize = 1024)

        val startDist = totalDistanceToTargets(sim)
        repeat(100) { sim.update() }
        val endDist = totalDistanceToTargets(sim)

        assertTrue(endDist < startDist)
        for (i in 0 until sim.cellCount) {
            assertTrue(sim.positionX(i).isFinite())
            assertTrue(sim.positionY(i).isFinite())
        }
    }

    private fun totalDistanceToTargets(sim: MorphSim): Float {
        var total = 0.0f
        for (i in 0 until sim.cellCount) {
            val dx = sim.dstXOf(i) - sim.positionX(i)
            val dy = sim.dstYOf(i) - sim.positionY(i)
            total += sqrt(dx * dx + dy * dy)
        }
        return total
    }

    private fun makeTestPreset(gridSize: Int, assignments: IntArray): Preset {
        val n = gridSize * gridSize
        val rgb = ByteArray(n * 3)
        for (i in 0 until n) {
            rgb[i * 3] = (200 + i).toByte()
            rgb[i * 3 + 1] = (100 + i * 3).toByte()
            rgb[i * 3 + 2] = (50 + i * 5).toByte()
        }
        return Preset(
            inner = UnprocessedPreset(
                name = "test",
                width = gridSize,
                height = gridSize,
                sourceImg = rgb,
            ),
            assignments = assignments,
        )
    }

    private class ReferenceStep(
        val posX: FloatArray,
        val posY: FloatArray,
        val velX: FloatArray,
        val velY: FloatArray,
        val age: IntArray,
    )

    private fun computeRustReferenceStep(sim: MorphSim, logicalSize: Int): ReferenceStep {
        val n = sim.cellCount
        val gridSize = sim.gridSize
        val pixelSize = logicalSize.toFloat() / gridSize.toFloat()
        val personalSpace = pixelSize * 0.95f
        val wallSpace = pixelSize * 0.95f * 0.5f

        val posX = FloatArray(n) { sim.positionX(it) }
        val posY = FloatArray(n) { sim.positionY(it) }
        val velX = FloatArray(n) { sim.velocityX(it) }
        val velY = FloatArray(n) { sim.velocityY(it) }
        val accX = FloatArray(n)
        val accY = FloatArray(n)
        val age = IntArray(n) { sim.ageOf(it) }

        val buckets = Array(n) { mutableListOf<Int>() }
        for (i in 0 until n) {
            val gx = floor(posX[i] / pixelSize).coerceIn(0f, (gridSize - 1).toFloat()).toInt()
            val gy = floor(posY[i] / pixelSize).coerceIn(0f, (gridSize - 1).toFloat()).toInt()
            buckets[gy * gridSize + gx].add(i)
        }

        for (i in 0 until n) {
            if (posX[i] < wallSpace) {
                accX[i] += (wallSpace - posX[i]) / wallSpace
            } else if (posX[i] > logicalSize - wallSpace) {
                accX[i] -= (posX[i] - (logicalSize - wallSpace)) / wallSpace
            }
            if (posY[i] < wallSpace) {
                accY[i] += (wallSpace - posY[i]) / wallSpace
            } else if (posY[i] > logicalSize - wallSpace) {
                accY[i] -= (posY[i] - (logicalSize - wallSpace)) / wallSpace
            }

            val elapsed = age[i].toFloat() / 60.0f
            val t = elapsed * 0.13f
            val factor = min(t * t * t, 1000.0f)
            val dx = sim.dstXOf(i) - posX[i]
            val dy = sim.dstYOf(i) - posY[i]
            val dist = sqrt(dx * dx + dy * dy)
            accX[i] += (dx * dist * factor) / logicalSize.toFloat()
            accY[i] += (dy * dist * factor) / logicalSize.toFloat()
        }

        for (i in 0 until n) {
            val col = (posX[i] / pixelSize).coerceAtLeast(0f).toInt()
            val row = (posY[i] / pixelSize).coerceAtLeast(0f).toInt()
            var avgX = 0f
            var avgY = 0f
            var count = 0f
            val myStroke = if (i == 3) 7 else 0
            for (dy in 0..2) {
                for (dx in 0..2) {
                    if (col + dx == 0 || row + dy == 0 || col + dx >= gridSize || row + dy >= gridSize) {
                        continue
                    }
                    val ncol = col + dx - 1
                    val nrow = row + dy - 1
                    for (other in buckets[nrow * gridSize + ncol]) {
                        if (other == i) continue
                        val ddx = posX[other] - posX[i]
                        val ddy = posY[other] - posY[i]
                        val dist = sqrt(ddx * ddx + ddy * ddy)
                        val w = if (dist > 0f && dist < personalSpace) {
                            val raw = (1.0f / dist) * (personalSpace - dist) / personalSpace
                            accX[i] -= ddx * raw
                            accY[i] -= ddy * raw
                            max(raw, 0f)
                        } else {
                            0f
                        }
                        val otherStroke = if (other == 3) 7 else 0
                        if (myStroke == otherStroke) {
                            accX[i] += ddx * w * 0.8f
                            accY[i] += ddy * w * 0.8f
                        }
                        avgX += velX[other] * w
                        avgY += velY[other] * w
                        count += w
                    }
                }
            }
            if (count > 0f) {
                avgX /= count
                avgY /= count
                accX[i] += (avgX - velX[i]) * 0.8f
                accY[i] += (avgY - velY[i]) * 0.8f
            }
        }

        for (i in 0 until n) {
            velX[i] = (velX[i] + accX[i]) * 0.97f
            velY[i] = (velY[i] + accY[i]) * 0.97f
            posX[i] += velX[i].coerceIn(-6.0f, 6.0f)
            posY[i] += velY[i].coerceIn(-6.0f, 6.0f)
            age[i] += 1
        }
        return ReferenceStep(posX, posY, velX, velY, age)
    }
}
