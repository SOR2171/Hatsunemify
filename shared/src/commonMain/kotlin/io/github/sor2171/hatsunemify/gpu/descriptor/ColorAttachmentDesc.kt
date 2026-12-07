package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUColor
import io.ygdrasil.webgpu.GPUIntegerCoordinate
import io.ygdrasil.webgpu.GPULoadOp
import io.ygdrasil.webgpu.GPURenderPassColorAttachment
import io.ygdrasil.webgpu.GPUStoreOp
import io.ygdrasil.webgpu.GPUTextureView

internal data class ColorAttachmentDesc(
    override val view: GPUTextureView,
    override val depthSlice: GPUIntegerCoordinate? = null,
    override val resolveTarget: GPUTextureView? = null,
    override val clearValue: GPUColor? = null,
    override val loadOp: GPULoadOp,
    override val storeOp: GPUStoreOp,
) : GPURenderPassColorAttachment
