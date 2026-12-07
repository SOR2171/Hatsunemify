package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUExtent3D
import io.ygdrasil.webgpu.GPUIntegerCoordinate
import io.ygdrasil.webgpu.GPUSize32
import io.ygdrasil.webgpu.GPUTextureDescriptor
import io.ygdrasil.webgpu.GPUTextureDimension
import io.ygdrasil.webgpu.GPUTextureFormat
import io.ygdrasil.webgpu.GPUTextureUsageFlags

internal data class TextureDesc(
    override val label: String = "",
    override val size: GPUExtent3D,
    override val mipLevelCount: GPUIntegerCoordinate = 1u,
    override val sampleCount: GPUSize32 = 1u,
    override val dimension: GPUTextureDimension = GPUTextureDimension.TwoD,
    override val format: GPUTextureFormat,
    override val usage: GPUTextureUsageFlags,
    override val viewFormats: List<GPUTextureFormat> = emptyList(),
) : GPUTextureDescriptor
