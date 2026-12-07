package io.github.sor2171.hatsunemify.gpu

class StagingSlot<T>(
    val index: Int,
    val buffer: T,
    var state: StagingSlotState = StagingSlotState.IDLE,
)
