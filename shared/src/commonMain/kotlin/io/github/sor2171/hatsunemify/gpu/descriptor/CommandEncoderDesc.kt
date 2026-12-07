package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUCommandEncoderDescriptor

internal data class CommandEncoderDesc(
    override val label: String = "",
) : GPUCommandEncoderDescriptor
