package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUQuerySet
import io.ygdrasil.webgpu.GPURenderPassColorAttachment
import io.ygdrasil.webgpu.GPURenderPassDepthStencilAttachment
import io.ygdrasil.webgpu.GPURenderPassDescriptor
import io.ygdrasil.webgpu.GPURenderPassTimestampWrites
import io.ygdrasil.webgpu.GPUSize64

internal data class RenderPassDesc(
    override val label: String = "",
    override val colorAttachments: List<GPURenderPassColorAttachment>,
    override val depthStencilAttachment: GPURenderPassDepthStencilAttachment? = null,
    override val occlusionQuerySet: GPUQuerySet? = null,
    override val timestampWrites: GPURenderPassTimestampWrites? = null,
    override val maxDrawCount: GPUSize64 = 50000000uL,
) : GPURenderPassDescriptor
