package io.github.sor2171.hatsunemify.gpu

import io.ygdrasil.webgpu.GPUBuffer
import io.ygdrasil.webgpu.GPUBufferDescriptor
import io.ygdrasil.webgpu.GPUBufferUsage
import io.ygdrasil.webgpu.GPUBufferUsageFlags
import io.ygdrasil.webgpu.GPUColor
import io.ygdrasil.webgpu.GPUDevice
import io.ygdrasil.webgpu.GPUErrorFilter
import io.ygdrasil.webgpu.GPUExtent3D
import io.ygdrasil.webgpu.GPUIntegerCoordinate
import io.ygdrasil.webgpu.GPULoadOp
import io.ygdrasil.webgpu.GPUMapMode
import io.ygdrasil.webgpu.GPUOrigin3D
import io.ygdrasil.webgpu.GPUQuerySet
import io.ygdrasil.webgpu.GPURenderPassColorAttachment
import io.ygdrasil.webgpu.GPURenderPassDepthStencilAttachment
import io.ygdrasil.webgpu.GPURenderPassDescriptor
import io.ygdrasil.webgpu.GPURenderPassTimestampWrites
import io.ygdrasil.webgpu.GPUShaderModuleCompilationHint
import io.ygdrasil.webgpu.GPUShaderModuleDescriptor
import io.ygdrasil.webgpu.GPUSize32
import io.ygdrasil.webgpu.GPUSize64
import io.ygdrasil.webgpu.GPUStoreOp
import io.ygdrasil.webgpu.GPUTexelCopyBufferInfo
import io.ygdrasil.webgpu.GPUTexelCopyTextureInfo
import io.ygdrasil.webgpu.GPUTexture
import io.ygdrasil.webgpu.GPUTextureAspect
import io.ygdrasil.webgpu.GPUTextureDescriptor
import io.ygdrasil.webgpu.GPUTextureDimension
import io.ygdrasil.webgpu.GPUTextureFormat
import io.ygdrasil.webgpu.GPUTextureUsage
import io.ygdrasil.webgpu.GPUTextureUsageFlags
import io.ygdrasil.webgpu.GPUTextureView
import io.ygdrasil.webgpu.mapInto

interface HeadlessGpuSession : AutoCloseable {
    val device: GPUDevice
}

expect suspend fun openHeadlessGpuSession(): HeadlessGpuSession?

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

private data class Extent3DDesc(
    override val width: GPUIntegerCoordinate,
    override val height: GPUIntegerCoordinate = 1u,
    override val depthOrArrayLayers: GPUIntegerCoordinate = 1u,
) : GPUExtent3D

private data class Origin3DDesc(
    override val x: GPUIntegerCoordinate = 0u,
    override val y: GPUIntegerCoordinate = 0u,
    override val z: GPUIntegerCoordinate = 0u,
) : GPUOrigin3D

private data class ColorDesc(
    override val r: Double,
    override val g: Double,
    override val b: Double,
    override val a: Double,
) : GPUColor

private data class ShaderModuleDesc(
    override val label: String = "",
    override val code: String,
    override val compilationHints: List<GPUShaderModuleCompilationHint> = emptyList(),
) : GPUShaderModuleDescriptor

private data class TextureDesc(
    override val label: String = "",
    override val size: GPUExtent3D,
    override val mipLevelCount: GPUIntegerCoordinate = 1u,
    override val sampleCount: GPUSize32 = 1u,
    override val dimension: GPUTextureDimension = GPUTextureDimension.TwoD,
    override val format: GPUTextureFormat,
    override val usage: GPUTextureUsageFlags,
    override val viewFormats: List<GPUTextureFormat> = emptyList(),
) : GPUTextureDescriptor

private data class BufferDesc(
    override val label: String = "",
    override val size: GPUSize64,
    override val usage: GPUBufferUsageFlags,
    override val mappedAtCreation: Boolean = false,
) : GPUBufferDescriptor

private data class ColorAttachmentDesc(
    override val view: GPUTextureView,
    override val depthSlice: GPUIntegerCoordinate? = null,
    override val resolveTarget: GPUTextureView? = null,
    override val clearValue: GPUColor? = null,
    override val loadOp: GPULoadOp,
    override val storeOp: GPUStoreOp,
) : GPURenderPassColorAttachment

private data class RenderPassDesc(
    override val label: String = "",
    override val colorAttachments: List<GPURenderPassColorAttachment>,
    override val depthStencilAttachment: GPURenderPassDepthStencilAttachment? = null,
    override val occlusionQuerySet: GPUQuerySet? = null,
    override val timestampWrites: GPURenderPassTimestampWrites? = null,
    override val maxDrawCount: GPUSize64 = 50000000uL,
) : GPURenderPassDescriptor

private data class TexelCopyTextureDesc(
    override val texture: GPUTexture,
    override val mipLevel: GPUIntegerCoordinate = 0u,
    override val origin: GPUOrigin3D = Origin3DDesc(),
    override val aspect: GPUTextureAspect = GPUTextureAspect.All,
) : GPUTexelCopyTextureInfo

private data class TexelCopyBufferDesc(
    override val buffer: GPUBuffer,
    override val offset: GPUSize64 = 0uL,
    override val bytesPerRow: GPUSize32? = null,
    override val rowsPerImage: GPUSize32? = null,
) : GPUTexelCopyBufferInfo
