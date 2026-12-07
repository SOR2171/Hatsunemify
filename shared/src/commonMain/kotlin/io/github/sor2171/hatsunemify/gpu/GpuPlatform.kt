package io.github.sor2171.hatsunemify.gpu

import io.ygdrasil.webgpu.GPUBuffer
import io.ygdrasil.webgpu.GPUDevice
import kotlinx.coroutines.CoroutineDispatcher

internal expect fun createGpuDispatcher(): CoroutineDispatcher

internal expect val supportsPipelinedAsyncReadback: Boolean

internal expect fun GPUBuffer.readMappedBytesInto(destination: ByteArray)

internal expect suspend fun pollGpuDeviceIfNeeded(device: GPUDevice)
