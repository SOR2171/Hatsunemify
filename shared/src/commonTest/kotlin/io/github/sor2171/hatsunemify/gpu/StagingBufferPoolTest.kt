package io.github.sor2171.hatsunemify.gpu

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StagingBufferPoolTest {

    @Test
    fun renderConfigValidatesAlignmentAndStagingCount() {
        val valid = VoronoiRenderConfig(width = 512, height = 512, stagingBufferCount = 2)
        assertEquals(2048, valid.bytesPerRow)
        assertEquals(512 * 512 * 4, valid.totalBytes)

        assertFailsWith<IllegalArgumentException> {
            VoronoiRenderConfig(width = 100, height = 100, stagingBufferCount = 2)
        }
        assertFailsWith<IllegalArgumentException> {
            VoronoiRenderConfig(width = 512, height = 512, stagingBufferCount = 1)
        }
        assertFailsWith<IllegalArgumentException> {
            VoronoiRenderConfig(width = 512, height = 512, stagingBufferCount = 4)
        }
    }

    @Test
    fun computeJfaStepsMatchesPowerOfTwoHalving() {
        assertContentEquals(intArrayOf(32, 16, 8, 4, 2, 1), computeJfaSteps(64, 64))
        assertContentEquals(intArrayOf(128, 64, 32, 16, 8, 4, 2, 1), computeJfaSteps(256, 256))
        assertContentEquals(intArrayOf(256, 128, 64, 32, 16, 8, 4, 2, 1), computeJfaSteps(384, 384))
        assertContentEquals(intArrayOf(256, 128, 64, 32, 16, 8, 4, 2, 1), computeJfaSteps(512, 512))
        assertContentEquals(intArrayOf(512, 256, 128, 64, 32, 16, 8, 4, 2, 1), computeJfaSteps(768, 768))
        assertContentEquals(intArrayOf(512, 256, 128, 64, 32, 16, 8, 4, 2, 1), computeJfaSteps(1024, 1024))
    }

    @Test
    fun stagingPoolTransitionsRoundRobinAndTracksDrops() {
        val pool = StagingBufferPool(listOf("slot0", "slot1"))
        assertTrue(pool.hasIdleSlot())

        val first = assertNotNull(pool.tryAcquire())
        assertEquals(0, first.index)
        assertEquals(StagingSlotState.IN_FLIGHT, first.state)

        val second = assertNotNull(pool.tryAcquire())
        assertEquals(1, second.index)
        assertEquals(StagingSlotState.IN_FLIGHT, second.state)
        assertFalse(pool.hasIdleSlot())

        assertNull(pool.tryAcquire())
        assertEquals(1L, pool.droppedAcquireCount)

        pool.markMapping(first)
        assertEquals(StagingSlotState.MAPPING, first.state)
        pool.markMapped(first)
        assertEquals(StagingSlotState.MAPPED, first.state)
        pool.releaseToIdle(first)
        assertEquals(StagingSlotState.IDLE, first.state)
        assertTrue(pool.hasIdleSlot())

        val reacquired = assertNotNull(pool.tryAcquire())
        assertEquals(0, reacquired.index)
        assertEquals(StagingSlotState.IN_FLIGHT, reacquired.state)

        assertFailsWith<IllegalArgumentException> {
            pool.markMapped(reacquired)
        }
        assertFailsWith<IllegalArgumentException> {
            pool.releaseToIdle(reacquired)
        }

        pool.abortToIdle(reacquired)
        assertEquals(StagingSlotState.IDLE, reacquired.state)
        pool.abortToIdle(second)
        assertEquals(StagingSlotState.IDLE, second.state)
    }
}
