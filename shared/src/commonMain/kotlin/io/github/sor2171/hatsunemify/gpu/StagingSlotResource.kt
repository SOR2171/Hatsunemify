package io.github.sor2171.hatsunemify.gpu

import io.ygdrasil.webgpu.GPUBuffer

internal class StagingSlotResource(
    val gpuBuffer: GPUBuffer,
    val cpuRgba: ByteArray,
)
