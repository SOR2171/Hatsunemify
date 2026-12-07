package io.github.sor2171.hatsunemify.gpu

import io.github.sor2171.hatsunemify.gpu.descriptor.BufferDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.ColorAttachmentDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.ColorDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.Extent3DDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.RenderPassDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.ShaderModuleDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.TexelCopyBufferDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.TexelCopyTextureDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.TextureDesc
import io.ygdrasil.webgpu.GPUBufferUsage
import io.ygdrasil.webgpu.GPUErrorFilter
import io.ygdrasil.webgpu.GPULoadOp
import io.ygdrasil.webgpu.GPUMapMode
import io.ygdrasil.webgpu.GPUStoreOp
import io.ygdrasil.webgpu.GPUTextureFormat
import io.ygdrasil.webgpu.GPUTextureUsage
import io.ygdrasil.webgpu.mapInto

/**
 * Minimal offscreen Spike:
 * 1. Opens a headless WebGPU device without any Surface/Window.
 * 2. Compiles [WgslShaders.SEED_WGSL] and validates zero WGSL compilation errors.
 * 3. Clears a 64x64 RGBA8Unorm offscreen texture to Hatsune Miku teal (57, 197, 187, 255).
 * 4. Copies to a MapRead staging buffer and reads back the 16,384 RGBA bytes.
 */
object WgpuOffscreenSpike {
    const val SIZE: Int = 64
    const val BYTES_PER_ROW: Int = SIZE * 4 // 256 bytes, exact WebGPU alignment
    const val TOTAL_BYTES: Int = SIZE * BYTES_PER_ROW // 16384 bytes

    suspend fun runClearAndReadback(): ByteArray? {
        val session = openHeadlessGpuSession() ?: return null
        return session.use { active ->
            val device = active.device

            device.pushErrorScope(GPUErrorFilter.Validation)
            val shaderModule = device.createShaderModule(
                ShaderModuleDesc(
                    label = "seed.wgsl",
                    code = WgslShaders.SEED_WGSL,
                ),
            )
            val shaderError = device.popErrorScope().getOrThrow()
            check(shaderError == null) { "SEED_WGSL validation error: $shaderError" }

            val texture = device.createTexture(
                TextureDesc(
                    label = "spike-offscreen",
                    size = Extent3DDesc(SIZE.toUInt(), SIZE.toUInt(), 1u),
                    format = GPUTextureFormat.RGBA8Unorm,
                    usage = setOf(GPUTextureUsage.RenderAttachment, GPUTextureUsage.CopySrc),
                ),
            )
            val textureView = texture.createView()

            val stagingBuffer = device.createBuffer(
                BufferDesc(
                    label = "spike-staging",
                    size = TOTAL_BYTES.toULong(),
                    usage = setOf(GPUBufferUsage.CopyDst, GPUBufferUsage.MapRead),
                ),
            )

            val encoder = device.createCommandEncoder()
            val renderPass = encoder.beginRenderPass(
                RenderPassDesc(
                    label = "spike-clear",
                    colorAttachments = listOf(
                        ColorAttachmentDesc(
                            view = textureView,
                            clearValue = ColorDesc(
                                r = 57.0 / 255.0,
                                g = 197.0 / 255.0,
                                b = 187.0 / 255.0,
                                a = 1.0,
                            ),
                            loadOp = GPULoadOp.Clear,
                            storeOp = GPUStoreOp.Store,
                        ),
                    ),
                ),
            )
            renderPass.end()

            encoder.copyTextureToBuffer(
                source = TexelCopyTextureDesc(texture = texture),
                destination = TexelCopyBufferDesc(
                    buffer = stagingBuffer,
                    bytesPerRow = BYTES_PER_ROW.toUInt(),
                    rowsPerImage = SIZE.toUInt(),
                ),
                copySize = Extent3DDesc(SIZE.toUInt(), SIZE.toUInt(), 1u),
            )

            val commandBuffer = encoder.finish()
            try {
                device.queue.submit(listOf(commandBuffer))
                stagingBuffer.mapAsync(setOf(GPUMapMode.Read)).getOrThrow()
                val out = ByteArray(TOTAL_BYTES)
                @Suppress("DEPRECATION")
                stagingBuffer.mapInto(out)
                stagingBuffer.unmap()
                out
            } finally {
                commandBuffer.close()
                encoder.close()
                stagingBuffer.close()
                textureView.close()
                texture.close()
                shaderModule.close()
            }
        }
    }
}
