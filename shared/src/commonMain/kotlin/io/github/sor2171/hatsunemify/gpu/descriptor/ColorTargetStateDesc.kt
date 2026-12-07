package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUBlendState
import io.ygdrasil.webgpu.GPUColorTargetState
import io.ygdrasil.webgpu.GPUColorWrite
import io.ygdrasil.webgpu.GPUColorWriteFlags
import io.ygdrasil.webgpu.GPUTextureFormat

internal data class ColorTargetStateDesc(
    override val format: GPUTextureFormat = GPUTextureFormat.RGBA8Unorm,
    override val blend: GPUBlendState? = null,
    override val writeMask: GPUColorWriteFlags = setOf(GPUColorWrite.All),
) : GPUColorTargetState
