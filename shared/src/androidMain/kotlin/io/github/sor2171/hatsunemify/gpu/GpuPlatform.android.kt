package io.github.sor2171.hatsunemify.gpu

import io.ygdrasil.webgpu.GPUBuffer
import io.ygdrasil.webgpu.GPUDevice
import io.ygdrasil.webgpu.mapInto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi

@OptIn(ExperimentalCoroutinesApi::class)
internal actual fun createGpuDispatcher(): CoroutineDispatcher =
    Dispatchers.Default.limitedParallelism(1)

internal actual val supportsPipelinedAsyncReadback: Boolean = false

internal actual fun GPUBuffer.readMappedBytesInto(destination: ByteArray) {
    @Suppress("DEPRECATION")
    mapInto(destination)
}

internal actual suspend fun pollGpuDeviceIfNeeded(device: GPUDevice) {
    // Native wgpu4k Buffer.mapAsync already drives wgpuDevicePoll(device.handler, true, null).
}
