package io.github.sor2171.hatsunemify.gpu

import io.ygdrasil.webgpu.Adapter
import io.ygdrasil.webgpu.GPUDevice
import io.ygdrasil.webgpu.requestAdapter

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(obj) => obj == null")
private external fun isJsNullish(obj: JsAny): Boolean

private class WebHeadlessGpuSession(
    private val adapter: Adapter,
    override val device: GPUDevice,
) : HeadlessGpuSession {
    override fun close() {
        device.close()
        adapter.close()
    }
}

@OptIn(ExperimentalWasmJsInterop::class)
actual suspend fun openHeadlessGpuSession(): HeadlessGpuSession? {
    val adapter = requestAdapter().getOrNull() ?: return null
    if (isJsNullish(adapter.handler)) {
        return null
    }
    val device = adapter.requestDevice().getOrElse { err ->
        adapter.close()
        throw err
    }
    return WebHeadlessGpuSession(adapter, device)
}
