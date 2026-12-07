package io.github.sor2171.hatsunemify.gpu

data class FrameMetrics(
    val renderAndReadbackMs: Double,
    val readbackOnlyMs: Double,
    val droppedReadbackFrames: Long,
)
