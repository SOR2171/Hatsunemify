package io.github.sor2171.hatsunemify.gpu

import ffi.LibraryLoader
import ffi.NativeAddress
import ffi.memoryScope
import io.ygdrasil.webgpu.Adapter
import io.ygdrasil.webgpu.GPUDevice
import io.ygdrasil.webgpu.WGPU
import io.ygdrasil.wgpu.WGPUAdapter
import io.ygdrasil.wgpu.WGPURequestAdapterCallback
import io.ygdrasil.wgpu.WGPURequestAdapterCallbackInfo
import io.ygdrasil.wgpu.WGPURequestAdapterOptions
import io.ygdrasil.wgpu.WGPURequestAdapterStatus
import io.ygdrasil.wgpu.WGPURequestAdapterStatus_Success
import io.ygdrasil.wgpu.WGPUStringView
import io.ygdrasil.wgpu.wgpuInstanceRequestAdapter

private class NativeHeadlessGpuSession(
    private val wgpu: WGPU,
    private val adapter: Adapter,
    override val device: GPUDevice,
) : HeadlessGpuSession {
    override fun close() {
        device.close()
        adapter.close()
        wgpu.close()
    }
}

actual suspend fun openHeadlessGpuSession(): HeadlessGpuSession? {
    LibraryLoader.load()
    val wgpu = WGPU.createInstance() ?: return null
    val adapter = memoryScope { scope ->
        val options = WGPURequestAdapterOptions.allocate(scope)
        var fetchedAdapter: WGPUAdapter? = null
        val callback = WGPURequestAdapterCallback.allocate(
            scope,
            object : WGPURequestAdapterCallback {
                override fun invoke(
                    status: WGPURequestAdapterStatus,
                    adapter: WGPUAdapter?,
                    message: WGPUStringView?,
                    userdata1: NativeAddress?,
                    userdata2: NativeAddress?,
                ) {
                    if (status == WGPURequestAdapterStatus_Success && adapter != null) {
                        fetchedAdapter = adapter
                    }
                }
            },
        )
        val callbackInfo = WGPURequestAdapterCallbackInfo.allocate(scope).apply {
            this.callback = callback
            this.userdata2 = scope.bufferOfAddress(callback.handler).handler
        }
        wgpuInstanceRequestAdapter(wgpu.handler, options, callbackInfo)
        fetchedAdapter?.let(::Adapter)
    }
    if (adapter == null) {
        wgpu.close()
        return null
    }
    val device = adapter.requestDevice().getOrElse { err ->
        adapter.close()
        wgpu.close()
        throw err
    }
    return NativeHeadlessGpuSession(wgpu, adapter, device)
}
