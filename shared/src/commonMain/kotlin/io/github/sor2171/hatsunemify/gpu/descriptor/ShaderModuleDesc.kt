package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUShaderModuleCompilationHint
import io.ygdrasil.webgpu.GPUShaderModuleDescriptor

internal data class ShaderModuleDesc(
    override val label: String = "",
    override val code: String,
    override val compilationHints: List<GPUShaderModuleCompilationHint> = emptyList(),
) : GPUShaderModuleDescriptor
