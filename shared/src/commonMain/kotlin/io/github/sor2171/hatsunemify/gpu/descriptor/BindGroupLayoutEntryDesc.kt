package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUBindGroupLayoutEntry
import io.ygdrasil.webgpu.GPUBufferBindingLayout
import io.ygdrasil.webgpu.GPUIndex32
import io.ygdrasil.webgpu.GPUSamplerBindingLayout
import io.ygdrasil.webgpu.GPUShaderStageFlags
import io.ygdrasil.webgpu.GPUStorageTextureBindingLayout
import io.ygdrasil.webgpu.GPUTextureBindingLayout

internal data class BindGroupLayoutEntryDesc(
    override val binding: GPUIndex32,
    override val visibility: GPUShaderStageFlags,
    override val buffer: GPUBufferBindingLayout? = null,
    override val sampler: GPUSamplerBindingLayout? = null,
    override val texture: GPUTextureBindingLayout? = null,
    override val storageTexture: GPUStorageTextureBindingLayout? = null,
) : GPUBindGroupLayoutEntry
