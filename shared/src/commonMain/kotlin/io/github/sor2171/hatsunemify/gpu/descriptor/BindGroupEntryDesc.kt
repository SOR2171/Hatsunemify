package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUBindGroupEntry
import io.ygdrasil.webgpu.GPUBindingResource
import io.ygdrasil.webgpu.GPUIndex32

internal data class BindGroupEntryDesc(
    override val binding: GPUIndex32,
    override val resource: GPUBindingResource,
) : GPUBindGroupEntry
