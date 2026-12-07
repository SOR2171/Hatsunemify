package io.github.sor2171.hatsunemify.gpu

class StagingBufferPool<T>(items: List<T>) {
    init {
        require(items.isNotEmpty()) { "StagingBufferPool requires at least 1 slot" }
    }

    private val slots: List<StagingSlot<T>> = items.mapIndexed { idx, item -> StagingSlot(idx, item) }
    private var cursor: Int = 0

    var droppedAcquireCount: Long = 0L
        private set

    fun tryAcquire(): StagingSlot<T>? {
        val count = slots.size
        for (offset in 0 until count) {
            val idx = (cursor + offset) % count
            val slot = slots[idx]
            if (slot.state == StagingSlotState.IDLE) {
                slot.state = StagingSlotState.IN_FLIGHT
                cursor = (idx + 1) % count
                return slot
            }
        }
        droppedAcquireCount += 1L
        return null
    }

    fun markMapping(slot: StagingSlot<T>) {
        require(slot.state == StagingSlotState.IN_FLIGHT) {
            "Expected slot ${slot.index} to be IN_FLIGHT before MAPPING, was ${slot.state}"
        }
        slot.state = StagingSlotState.MAPPING
    }

    fun markMapped(slot: StagingSlot<T>) {
        require(slot.state == StagingSlotState.MAPPING) {
            "Expected slot ${slot.index} to be MAPPING before MAPPED, was ${slot.state}"
        }
        slot.state = StagingSlotState.MAPPED
    }

    fun releaseToIdle(slot: StagingSlot<T>) {
        require(slot.state == StagingSlotState.MAPPED) {
            "Expected slot ${slot.index} to be MAPPED before IDLE, was ${slot.state}"
        }
        slot.state = StagingSlotState.IDLE
    }

    fun abortToIdle(slot: StagingSlot<T>) {
        if (slot.state != StagingSlotState.IDLE) {
            slot.state = StagingSlotState.IDLE
        }
    }

    fun hasIdleSlot(): Boolean = slots.any { it.state == StagingSlotState.IDLE }

    fun allSlots(): List<StagingSlot<T>> = slots
}
