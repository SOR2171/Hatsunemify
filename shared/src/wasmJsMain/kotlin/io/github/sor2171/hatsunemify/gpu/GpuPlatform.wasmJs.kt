package io.github.sor2171.hatsunemify.gpu

import io.ygdrasil.webgpu.GPUBuffer
import io.ygdrasil.webgpu.GPUDevice
import io.ygdrasil.webgpu.mapInto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.khronos.webgl.Int32Array
import org.khronos.webgl.get

internal actual fun createGpuDispatcher(): CoroutineDispatcher = Dispatchers.Main

internal actual val supportsPipelinedAsyncReadback: Boolean = true

internal actual fun GPUBuffer.readMappedBytesInto(destination: ByteArray) {
    val byteCount = destination.size
    if (byteCount == 0) return
    if (byteCount % 4 != 0) {
        @Suppress("DEPRECATION")
        mapInto(destination)
        return
    }
    val mapped = getMappedRange(0uL, byteCount.toULong())
    val intView = Int32Array(mapped)
    val intCount = byteCount / 4
    var outIdx = 0
    for (i in 0 until intCount) {
        val word = intView[i]
        destination[outIdx] = (word and 0xFF).toByte()
        destination[outIdx + 1] = ((word ushr 8) and 0xFF).toByte()
        destination[outIdx + 2] = ((word ushr 16) and 0xFF).toByte()
        destination[outIdx + 3] = ((word ushr 24) and 0xFF).toByte()
        outIdx += 4
    }
}

internal actual suspend fun pollGpuDeviceIfNeeded(device: GPUDevice) {
    // Browser WebGPU resolves mapAsync promises via microtasks.
}
