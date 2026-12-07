package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUBufferBindingLayout
import io.ygdrasil.webgpu.GPUBufferBindingType
import io.ygdrasil.webgpu.GPUSize64

internal data class BufferBindingLayoutDesc(
    override val type: GPUBufferBindingType = GPUBufferBindingType.Uniform,
    override val hasDynamicOffset: Boolean = false,
    override val minBindingSize: GPUSize64 = 0uL,
) : GPUBufferBindingLayout
