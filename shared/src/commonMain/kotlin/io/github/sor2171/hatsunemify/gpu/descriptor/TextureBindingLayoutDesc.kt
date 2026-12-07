package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUTextureBindingLayout
import io.ygdrasil.webgpu.GPUTextureSampleType
import io.ygdrasil.webgpu.GPUTextureViewDimension

internal data class TextureBindingLayoutDesc(
    override val sampleType: GPUTextureSampleType = GPUTextureSampleType.UnfilterableFloat,
    override val viewDimension: GPUTextureViewDimension = GPUTextureViewDimension.TwoD,
    override val multisampled: Boolean = false,
) : GPUTextureBindingLayout
