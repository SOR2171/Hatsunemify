package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUColorTargetState
import io.ygdrasil.webgpu.GPUFragmentState
import io.ygdrasil.webgpu.GPUShaderModule

internal data class FragmentStateDesc(
    override val module: GPUShaderModule,
    override val entryPoint: String? = "fs_main",
    override val constants: Map<String, Double> = emptyMap(),
    override val targets: List<GPUColorTargetState>,
) : GPUFragmentState
