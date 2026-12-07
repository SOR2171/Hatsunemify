package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUShaderModule
import io.ygdrasil.webgpu.GPUVertexBufferLayout
import io.ygdrasil.webgpu.GPUVertexState

internal data class VertexStateDesc(
    override val module: GPUShaderModule,
    override val entryPoint: String? = "vs_main",
    override val constants: Map<String, Double> = emptyMap(),
    override val buffers: List<GPUVertexBufferLayout> = emptyList(),
) : GPUVertexState
