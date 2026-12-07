package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUBufferDescriptor
import io.ygdrasil.webgpu.GPUBufferUsageFlags
import io.ygdrasil.webgpu.GPUSize64

internal data class BufferDesc(
    override val label: String = "",
    override val size: GPUSize64,
    override val usage: GPUBufferUsageFlags,
    override val mappedAtCreation: Boolean = false,
) : GPUBufferDescriptor
