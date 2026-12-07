package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUBuffer
import io.ygdrasil.webgpu.GPUBufferBinding
import io.ygdrasil.webgpu.GPUSize64

internal data class BufferBindingDesc(
    override val buffer: GPUBuffer,
    override val offset: GPUSize64 = 0uL,
    override val size: GPUSize64? = null,
) : GPUBufferBinding
