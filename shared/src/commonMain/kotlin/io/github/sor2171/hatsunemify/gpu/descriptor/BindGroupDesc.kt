package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUBindGroupDescriptor
import io.ygdrasil.webgpu.GPUBindGroupEntry
import io.ygdrasil.webgpu.GPUBindGroupLayout

internal data class BindGroupDesc(
    override val label: String = "",
    override val layout: GPUBindGroupLayout,
    override val entries: List<GPUBindGroupEntry>,
) : GPUBindGroupDescriptor
