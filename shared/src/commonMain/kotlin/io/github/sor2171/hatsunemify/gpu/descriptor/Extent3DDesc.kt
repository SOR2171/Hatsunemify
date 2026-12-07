package io.github.sor2171.hatsunemify.gpu.descriptor

import io.ygdrasil.webgpu.GPUExtent3D
import io.ygdrasil.webgpu.GPUIntegerCoordinate

internal data class Extent3DDesc(
    override val width: GPUIntegerCoordinate,
    override val height: GPUIntegerCoordinate = 1u,
    override val depthOrArrayLayers: GPUIntegerCoordinate = 1u,
) : GPUExtent3D
