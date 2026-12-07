package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUDepthStencilState
import io.ygdrasil.webgpu.GPUFragmentState
import io.ygdrasil.webgpu.GPUMultisampleState
import io.ygdrasil.webgpu.GPUPipelineLayout
import io.ygdrasil.webgpu.GPUPrimitiveState
import io.ygdrasil.webgpu.GPURenderPipelineDescriptor
import io.ygdrasil.webgpu.GPUVertexState

internal data class RenderPipelineDesc(
    override val label: String = "",
    override val layout: GPUPipelineLayout? = null,
    override val vertex: GPUVertexState,
    override val primitive: GPUPrimitiveState,
    override val depthStencil: GPUDepthStencilState? = null,
    override val multisample: GPUMultisampleState = MultisampleStateDesc(),
    override val fragment: GPUFragmentState? = null,
) : GPURenderPipelineDescriptor
