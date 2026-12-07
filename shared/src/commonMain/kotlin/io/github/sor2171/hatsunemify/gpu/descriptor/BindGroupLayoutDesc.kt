package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUBindGroupLayoutDescriptor
import io.ygdrasil.webgpu.GPUBindGroupLayoutEntry

internal data class BindGroupLayoutDesc(
    override val label: String = "",
    override val entries: List<GPUBindGroupLayoutEntry>,
) : GPUBindGroupLayoutDescriptor
