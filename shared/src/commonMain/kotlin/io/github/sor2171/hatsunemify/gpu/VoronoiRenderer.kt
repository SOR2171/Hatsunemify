package io.github.sor2171.hatsunemify.gpu

import kotlinx.coroutines.CoroutineScope
import kotlin.math.max

fun computeJfaSteps(width: Int, height: Int): IntArray {
    require(width > 0 && height > 0) {
        "Render dimensions must be positive: ${width}x$height"
    }
    val maxDim = max(width, height)
    var step = 1
    while (step < maxDim) {
        step = step shl 1
    }
    step = step shr 1
    if (step < 1) {
        return IntArray(0)
    }
    val steps = mutableListOf<Int>()
    while (step >= 1) {
        steps.add(step)
        step = step shr 1
    }
    return steps.toIntArray()
}

interface VoronoiRenderer : AutoCloseable {
    val backendName: String
        get() = "WebGPU"
    val width: Int
    val height: Int
    val seedCount: Int
    val totalBytes: Int
        get() = width * height * 4
    val droppedReadbackFrames: Long

    fun uploadColors(colors: FloatArray, seedCount: Int)

    suspend fun renderFrameToRgba(
        positions: FloatArray,
        logicalSize: Int,
        destination: ByteArray,
    ): FrameMetrics

    fun trySubmitFrame(
        positions: FloatArray,
        logicalSize: Int,
        readbackScope: CoroutineScope,
        onFrameReady: (rgba: ByteArray, metrics: FrameMetrics) -> Unit,
        onError: (Throwable) -> Unit = {},
    ): Boolean
}
