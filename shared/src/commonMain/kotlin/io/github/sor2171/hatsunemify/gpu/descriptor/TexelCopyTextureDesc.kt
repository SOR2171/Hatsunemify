package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUIntegerCoordinate
import io.ygdrasil.webgpu.GPUOrigin3D
import io.ygdrasil.webgpu.GPUTexelCopyTextureInfo
import io.ygdrasil.webgpu.GPUTexture
import io.ygdrasil.webgpu.GPUTextureAspect

internal data class TexelCopyTextureDesc(
    override val texture: GPUTexture,
    override val mipLevel: GPUIntegerCoordinate = 0u,
    override val origin: GPUOrigin3D = Origin3DDesc(),
    override val aspect: GPUTextureAspect = GPUTextureAspect.All,
) : GPUTexelCopyTextureInfo
