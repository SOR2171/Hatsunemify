package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUMultisampleState
import io.ygdrasil.webgpu.GPUSize32

internal data class MultisampleStateDesc(
    override val count: GPUSize32 = 1u,
    override val mask: UInt = 0xFFFFFFFFu,
    override val alphaToCoverageEnabled: Boolean = false,
) : GPUMultisampleState
