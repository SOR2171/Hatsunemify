package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUCullMode
import io.ygdrasil.webgpu.GPUFrontFace
import io.ygdrasil.webgpu.GPUIndexFormat
import io.ygdrasil.webgpu.GPUPrimitiveState
import io.ygdrasil.webgpu.GPUPrimitiveTopology

internal data class PrimitiveStateDesc(
    override val topology: GPUPrimitiveTopology,
    override val stripIndexFormat: GPUIndexFormat? = null,
    override val frontFace: GPUFrontFace = GPUFrontFace.CCW,
    override val cullMode: GPUCullMode = GPUCullMode.None,
    override val unclippedDepth: Boolean = false,
) : GPUPrimitiveState
