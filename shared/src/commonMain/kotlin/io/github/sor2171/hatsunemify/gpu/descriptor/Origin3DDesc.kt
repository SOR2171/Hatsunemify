package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUIntegerCoordinate
import io.ygdrasil.webgpu.GPUOrigin3D

internal data class Origin3DDesc(
    override val x: GPUIntegerCoordinate = 0u,
    override val y: GPUIntegerCoordinate = 0u,
    override val z: GPUIntegerCoordinate = 0u,
) : GPUOrigin3D
