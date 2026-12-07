package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUBindGroupLayout
import io.ygdrasil.webgpu.GPUPipelineLayoutDescriptor

internal data class PipelineLayoutDesc(
    override val label: String = "",
    override val bindGroupLayouts: List<GPUBindGroupLayout>,
) : GPUPipelineLayoutDescriptor
