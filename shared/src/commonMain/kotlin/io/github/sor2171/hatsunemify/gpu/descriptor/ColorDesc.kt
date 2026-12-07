package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUColor

internal data class ColorDesc(
    override val r: Double,
    override val g: Double,
    override val b: Double,
    override val a: Double,
) : GPUColor
