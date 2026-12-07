package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUBuffer
import io.ygdrasil.webgpu.GPUSize32
import io.ygdrasil.webgpu.GPUSize64
import io.ygdrasil.webgpu.GPUTexelCopyBufferInfo

internal data class TexelCopyBufferDesc(
    override val buffer: GPUBuffer,
    override val offset: GPUSize64 = 0uL,
    override val bytesPerRow: GPUSize32? = null,
    override val rowsPerImage: GPUSize32? = null,
) : GPUTexelCopyBufferInfo
