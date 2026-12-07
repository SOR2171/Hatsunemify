package io.github.sor2171.hatsunemify.gpu

import io.ygdrasil.webgpu.GPUDevice

interface HeadlessGpuSession : AutoCloseable {
    val device: GPUDevice
}

expect suspend fun openHeadlessGpuSession(): HeadlessGpuSession?
