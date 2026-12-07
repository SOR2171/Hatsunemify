package io.github.sor2171.hatsunemify.gpu

import io.github.sor2171.hatsunemify.gpu.descriptor.BindGroupDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.BindGroupEntryDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.BindGroupLayoutDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.BindGroupLayoutEntryDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.BufferBindingDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.BufferBindingLayoutDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.BufferDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.ColorAttachmentDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.ColorDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.ColorTargetStateDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.CommandEncoderDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.Extent3DDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.FragmentStateDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.PipelineLayoutDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.PrimitiveStateDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.RenderPassDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.RenderPipelineDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.ShaderModuleDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.TexelCopyBufferDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.TexelCopyBufferLayoutDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.TexelCopyTextureDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.TextureBindingLayoutDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.TextureDesc
import io.github.sor2171.hatsunemify.gpu.descriptor.VertexStateDesc
import io.ygdrasil.webgpu.GPUBindGroup
import io.ygdrasil.webgpu.GPUBindGroupLayout
import io.ygdrasil.webgpu.GPUBuffer
import io.ygdrasil.webgpu.GPUBufferBindingType
import io.ygdrasil.webgpu.GPUBufferUsage
import io.ygdrasil.webgpu.GPUErrorFilter
import io.ygdrasil.webgpu.GPULoadOp
import io.ygdrasil.webgpu.GPUMapMode
import io.ygdrasil.webgpu.GPUPipelineLayout
import io.ygdrasil.webgpu.GPUPrimitiveTopology
import io.ygdrasil.webgpu.GPURenderPipeline
import io.ygdrasil.webgpu.GPUShaderModule
import io.ygdrasil.webgpu.GPUShaderStage
import io.ygdrasil.webgpu.GPUStoreOp
import io.ygdrasil.webgpu.GPUTexture
import io.ygdrasil.webgpu.GPUTextureFormat
import io.ygdrasil.webgpu.GPUTextureSampleType
import io.ygdrasil.webgpu.GPUTextureUsage
import io.ygdrasil.webgpu.GPUTextureView
import io.ygdrasil.webgpu.GPUTextureViewDimension
import io.ygdrasil.webgpu.writeBuffer
import io.ygdrasil.webgpu.writeTexture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.time.TimeSource

private const val SEED_TEX_WIDTH = 1024
private const val PARAMS_STRUCT_BYTES = 16uL

suspend fun createWgpuVoronoiRenderer(
    config: VoronoiRenderConfig = VoronoiRenderConfig(),
): WgpuVoronoiRenderer? {
    val session = openHeadlessGpuSession() ?: return null
    return try {
        WgpuVoronoiRenderer.create(session, config)
    } catch (t: Throwable) {
        session.close()
        throw t
    }
}

class WgpuVoronoiRenderer private constructor(
    private val session: HeadlessGpuSession,
    private val config: VoronoiRenderConfig,
    private val clearModule: GPUShaderModule,
    private val seedModule: GPUShaderModule,
    private val jfaModule: GPUShaderModule,
    private val shadeModule: GPUShaderModule,
    private val clearBgl: GPUBindGroupLayout,
    private val seedBgl: GPUBindGroupLayout,
    private val jfaBgl: GPUBindGroupLayout,
    private val shadeBgl: GPUBindGroupLayout,
    private val clearPipelineLayout: GPUPipelineLayout,
    private val seedPipelineLayout: GPUPipelineLayout,
    private val jfaPipelineLayout: GPUPipelineLayout,
    private val shadePipelineLayout: GPUPipelineLayout,
    private val clearPipeline: GPURenderPipeline,
    private val seedPipeline: GPURenderPipeline,
    private val jfaPipeline: GPURenderPipeline,
    private val shadePipeline: GPURenderPipeline,
    private val idsA: GPUTexture,
    private val idsAView: GPUTextureView,
    private val idsB: GPUTexture,
    private val idsBView: GPUTextureView,
    private val colorTex: GPUTexture,
    private val colorView: GPUTextureView,
    private val paramsCommonBuf: GPUBuffer,
    private val paramsJfaBuf: GPUBuffer,
    private val jfaSteps: IntArray,
    private val uniformStride: Int,
    private val clearBg: GPUBindGroup,
    private val stagingPool: StagingBufferPool<StagingSlotResource>,
) : VoronoiRenderer {

    private val device = session.device

    private var seedTexHeight: Int = 1
    private var seedTex: GPUTexture = createSeedTexture(seedTexHeight)
    private var seedTexView: GPUTextureView = seedTex.createView()
    private var colorLookupTex: GPUTexture = createColorLookupTexture(seedTexHeight)
    private var colorLookupTexView: GPUTextureView = colorLookupTex.createView()

    private var seedUploadBuffer: FloatArray = FloatArray(SEED_TEX_WIDTH * seedTexHeight * 2)
    private var colorUploadBuffer: FloatArray = FloatArray(SEED_TEX_WIDTH * seedTexHeight * 4)

    private var seedBg: GPUBindGroup = createSeedBindGroup()
    private var jfaBgAToB: GPUBindGroup = createJfaBindGroup("jfa_a_to_b", idsAView)
    private var jfaBgBToA: GPUBindGroup = createJfaBindGroup("jfa_b_to_a", idsBView)
    private var shadeBgA: GPUBindGroup = createShadeBindGroup("shade_a", idsAView)
    private var shadeBgB: GPUBindGroup = createShadeBindGroup("shade_b", idsBView)

    private var isClosed: Boolean = false

    override val width: Int
        get() = config.width

    override val height: Int
        get() = config.height

    override var seedCount: Int = 0
        private set

    override val droppedReadbackFrames: Long
        get() = stagingPool.droppedAcquireCount

    override fun uploadColors(colors: FloatArray, seedCount: Int) {
        check(!isClosed) { "WgpuVoronoiRenderer is closed" }
        require(seedCount > 0) { "seedCount must be positive: $seedCount" }
        require(colors.size >= seedCount * 4) {
            "Expected at least ${seedCount * 4} color floats, got ${colors.size}"
        }

        val requiredTexHeight = max(1, (seedCount + SEED_TEX_WIDTH - 1) / SEED_TEX_WIDTH)
        if (requiredTexHeight != seedTexHeight) {
            recreateSeedAndColorTextures(requiredTexHeight)
        }

        this.seedCount = seedCount
        colors.copyInto(
            destination = colorUploadBuffer,
            destinationOffset = 0,
            startIndex = 0,
            endIndex = seedCount * 4,
        )

        @Suppress("DEPRECATION")
        device.queue.writeTexture(
            destination = TexelCopyTextureDesc(texture = colorLookupTex),
            data = colorUploadBuffer,
            dataLayout = TexelCopyBufferLayoutDesc(
                bytesPerRow = (SEED_TEX_WIDTH * 16).toUInt(),
                rowsPerImage = seedTexHeight.toUInt(),
            ),
            size = Extent3DDesc(SEED_TEX_WIDTH.toUInt(), seedTexHeight.toUInt(), 1u),
        )

        @Suppress("DEPRECATION")
        device.queue.writeBuffer(
            buffer = paramsCommonBuf,
            bufferOffset = 0uL,
            data = intArrayOf(config.width, config.height, seedCount, 0),
        )
    }

    override suspend fun renderFrameToRgba(
        positions: FloatArray,
        logicalSize: Int,
        destination: ByteArray,
    ): FrameMetrics {
        check(!isClosed) { "WgpuVoronoiRenderer is closed" }
        require(destination.size == config.totalBytes) {
            "Expected ${config.totalBytes} destination bytes, got ${destination.size}"
        }

        val slot = stagingPool.tryAcquire()
            ?: error("No IDLE staging buffer available for synchronous renderFrameToRgba")
        val totalStart = TimeSource.Monotonic.markNow()
        try {
            encodeAndSubmit(positions, logicalSize, slot.buffer.gpuBuffer)
            val readbackStart = TimeSource.Monotonic.markNow()
            stagingPool.markMapping(slot)
            slot.buffer.gpuBuffer.mapAsync(setOf(GPUMapMode.Read)).getOrThrow()
            pollGpuDeviceIfNeeded(device)
            stagingPool.markMapped(slot)
            slot.buffer.gpuBuffer.readMappedBytesInto(destination)
            slot.buffer.gpuBuffer.unmap()
            stagingPool.releaseToIdle(slot)

            val readbackMs = readbackStart.elapsedNow().inWholeNanoseconds / 1_000_000.0
            val totalMs = totalStart.elapsedNow().inWholeNanoseconds / 1_000_000.0
            return FrameMetrics(
                renderAndReadbackMs = totalMs,
                readbackOnlyMs = readbackMs,
                droppedReadbackFrames = stagingPool.droppedAcquireCount,
            )
        } catch (t: Throwable) {
            if (slot.state == StagingSlotState.MAPPING || slot.state == StagingSlotState.MAPPED) {
                safeUnmap(slot.buffer.gpuBuffer)
            }
            stagingPool.abortToIdle(slot)
            throw t
        }
    }

    override fun trySubmitFrame(
        positions: FloatArray,
        logicalSize: Int,
        readbackScope: CoroutineScope,
        onFrameReady: (rgba: ByteArray, metrics: FrameMetrics) -> Unit,
        onError: (Throwable) -> Unit,
    ): Boolean {
        if (isClosed) return false
        val slot = stagingPool.tryAcquire() ?: return false
        val totalStart = TimeSource.Monotonic.markNow()
        try {
            encodeAndSubmit(positions, logicalSize, slot.buffer.gpuBuffer)
        } catch (t: Throwable) {
            stagingPool.abortToIdle(slot)
            onError(t)
            return false
        }

        readbackScope.launch {
            try {
                val readbackStart = TimeSource.Monotonic.markNow()
                stagingPool.markMapping(slot)
                slot.buffer.gpuBuffer.mapAsync(setOf(GPUMapMode.Read)).getOrThrow()
                if (isClosed) {
                    safeUnmap(slot.buffer.gpuBuffer)
                    stagingPool.abortToIdle(slot)
                    return@launch
                }
                pollGpuDeviceIfNeeded(device)
                stagingPool.markMapped(slot)
                slot.buffer.gpuBuffer.readMappedBytesInto(slot.buffer.cpuRgba)
                slot.buffer.gpuBuffer.unmap()
                stagingPool.releaseToIdle(slot)

                val readbackMs = readbackStart.elapsedNow().inWholeNanoseconds / 1_000_000.0
                val totalMs = totalStart.elapsedNow().inWholeNanoseconds / 1_000_000.0
                onFrameReady(
                    slot.buffer.cpuRgba,
                    FrameMetrics(
                        renderAndReadbackMs = totalMs,
                        readbackOnlyMs = readbackMs,
                        droppedReadbackFrames = stagingPool.droppedAcquireCount,
                    ),
                )
            } catch (ce: CancellationException) {
                if (slot.state == StagingSlotState.MAPPING || slot.state == StagingSlotState.MAPPED) {
                    safeUnmap(slot.buffer.gpuBuffer)
                }
                stagingPool.abortToIdle(slot)
                throw ce
            } catch (t: Throwable) {
                if (slot.state == StagingSlotState.MAPPING || slot.state == StagingSlotState.MAPPED) {
                    safeUnmap(slot.buffer.gpuBuffer)
                }
                stagingPool.abortToIdle(slot)
                if (!isClosed) {
                    onError(t)
                }
            }
        }
        return true
    }

    private fun encodeAndSubmit(
        positions: FloatArray,
        logicalSize: Int,
        stagingBuffer: GPUBuffer,
    ) {
        val count = seedCount
        require(count > 0) { "Call uploadColors() with seedCount > 0 before rendering" }
        require(logicalSize > 0) { "logicalSize must be positive: $logicalSize" }
        require(positions.size >= count * 2) {
            "Expected at least ${count * 2} position floats, got ${positions.size}"
        }

        val scaleX = config.width.toFloat() / logicalSize.toFloat()
        val scaleY = config.height.toFloat() / logicalSize.toFloat()
        val floatCount = count * 2
        var i = 0
        while (i < floatCount) {
            seedUploadBuffer[i] = positions[i] * scaleX
            seedUploadBuffer[i + 1] = positions[i + 1] * scaleY
            i += 2
        }

        @Suppress("DEPRECATION")
        device.queue.writeTexture(
            destination = TexelCopyTextureDesc(texture = seedTex),
            data = seedUploadBuffer,
            dataLayout = TexelCopyBufferLayoutDesc(
                bytesPerRow = (SEED_TEX_WIDTH * 8).toUInt(),
                rowsPerImage = seedTexHeight.toUInt(),
            ),
            size = Extent3DDesc(SEED_TEX_WIDTH.toUInt(), seedTexHeight.toUInt(), 1u),
        )

        val encoder = device.createCommandEncoder(CommandEncoderDesc(label = "voronoi_jfa_encoder"))
        var commandBuffer = null as io.ygdrasil.webgpu.GPUCommandBuffer?
        try {
            // Pass 1: Clear ID texture A to 0xFFFFFFFF
            run {
                val pass = encoder.beginRenderPass(
                    RenderPassDesc(
                        label = "clear_ids_a",
                        colorAttachments = listOf(
                            ColorAttachmentDesc(
                                view = idsAView,
                                clearValue = ColorDesc(1.0, 1.0, 1.0, 1.0),
                                loadOp = GPULoadOp.Clear,
                                storeOp = GPUStoreOp.Store,
                            ),
                        ),
                    ),
                )
                pass.setPipeline(clearPipeline)
                pass.setBindGroup(0u, clearBg, emptyList())
                pass.draw(4u, 1u, 0u, 0u)
                pass.end()
            }

            // Pass 2: Seed splat into ID texture A
            run {
                val pass = encoder.beginRenderPass(
                    RenderPassDesc(
                        label = "seed_splat",
                        colorAttachments = listOf(
                            ColorAttachmentDesc(
                                view = idsAView,
                                loadOp = GPULoadOp.Load,
                                storeOp = GPUStoreOp.Store,
                            ),
                        ),
                    ),
                )
                pass.setPipeline(seedPipeline)
                pass.setBindGroup(0u, seedBg, emptyList())
                pass.draw(count.toUInt(), 1u, 0u, 0u)
                pass.end()
            }

            // Pass 3: JFA ping-pong A <-> B with pre-allocated dynamic uniform offsets
            var flip = false
            for (stepIdx in jfaSteps.indices) {
                val targetView = if (!flip) idsBView else idsAView
                val loadOp = if (stepIdx == 0) GPULoadOp.Clear else GPULoadOp.Load
                val clearVal = if (stepIdx == 0) ColorDesc(1.0, 1.0, 1.0, 1.0) else null
                val pass = encoder.beginRenderPass(
                    RenderPassDesc(
                        label = "jfa_step_$stepIdx",
                        colorAttachments = listOf(
                            ColorAttachmentDesc(
                                view = targetView,
                                clearValue = clearVal,
                                loadOp = loadOp,
                                storeOp = GPUStoreOp.Store,
                            ),
                        ),
                    ),
                )
                pass.setPipeline(jfaPipeline)
                pass.setBindGroup(
                    index = 0u,
                    bindGroup = if (!flip) jfaBgAToB else jfaBgBToA,
                    dynamicOffsetsData = listOf((stepIdx * uniformStride).toUInt()),
                )
                pass.draw(4u, 1u, 0u, 0u)
                pass.end()
                flip = !flip
            }

            // Pass 4: Shade final Voronoi ID texture to RGBA8 color texture
            run {
                val pass = encoder.beginRenderPass(
                    RenderPassDesc(
                        label = "shade",
                        colorAttachments = listOf(
                            ColorAttachmentDesc(
                                view = colorView,
                                clearValue = ColorDesc(0.0, 0.0, 0.0, 1.0),
                                loadOp = GPULoadOp.Clear,
                                storeOp = GPUStoreOp.Store,
                            ),
                        ),
                    ),
                )
                pass.setPipeline(shadePipeline)
                pass.setBindGroup(0u, if (flip) shadeBgB else shadeBgA, emptyList())
                pass.draw(4u, 1u, 0u, 0u)
                pass.end()
            }

            encoder.copyTextureToBuffer(
                source = TexelCopyTextureDesc(texture = colorTex),
                destination = TexelCopyBufferDesc(
                    buffer = stagingBuffer,
                    bytesPerRow = config.bytesPerRow.toUInt(),
                    rowsPerImage = config.height.toUInt(),
                ),
                copySize = Extent3DDesc(config.width.toUInt(), config.height.toUInt(), 1u),
            )

            val finished = encoder.finish()
            commandBuffer = finished
            device.queue.submit(listOf(finished))
        } finally {
            commandBuffer?.close()
            encoder.close()
        }
    }

    private fun recreateSeedAndColorTextures(newTexHeight: Int) {
        shadeBgB.close()
        shadeBgA.close()
        jfaBgBToA.close()
        jfaBgAToB.close()
        seedBg.close()
        colorLookupTexView.close()
        colorLookupTex.close()
        seedTexView.close()
        seedTex.close()

        seedTexHeight = newTexHeight
        seedTex = createSeedTexture(newTexHeight)
        seedTexView = seedTex.createView()
        colorLookupTex = createColorLookupTexture(newTexHeight)
        colorLookupTexView = colorLookupTex.createView()

        seedUploadBuffer = FloatArray(SEED_TEX_WIDTH * newTexHeight * 2)
        colorUploadBuffer = FloatArray(SEED_TEX_WIDTH * newTexHeight * 4)

        seedBg = createSeedBindGroup()
        jfaBgAToB = createJfaBindGroup("jfa_a_to_b", idsAView)
        jfaBgBToA = createJfaBindGroup("jfa_b_to_a", idsBView)
        shadeBgA = createShadeBindGroup("shade_a", idsAView)
        shadeBgB = createShadeBindGroup("shade_b", idsBView)
    }

    private fun createSeedTexture(texHeight: Int): GPUTexture = device.createTexture(
        TextureDesc(
            label = "seed_positions",
            size = Extent3DDesc(SEED_TEX_WIDTH.toUInt(), texHeight.toUInt(), 1u),
            format = GPUTextureFormat.RG32Float,
            usage = setOf(GPUTextureUsage.TextureBinding, GPUTextureUsage.CopyDst),
        ),
    )

    private fun createColorLookupTexture(texHeight: Int): GPUTexture = device.createTexture(
        TextureDesc(
            label = "color_lookup",
            size = Extent3DDesc(SEED_TEX_WIDTH.toUInt(), texHeight.toUInt(), 1u),
            format = GPUTextureFormat.RGBA32Float,
            usage = setOf(GPUTextureUsage.TextureBinding, GPUTextureUsage.CopyDst),
        ),
    )

    private fun createSeedBindGroup(): GPUBindGroup = device.createBindGroup(
        BindGroupDesc(
            label = "bg_seed_splat",
            layout = seedBgl,
            entries = listOf(
                BindGroupEntryDesc(binding = 0u, resource = seedTexView),
                BindGroupEntryDesc(
                    binding = 1u,
                    resource = BufferBindingDesc(buffer = paramsCommonBuf, offset = 0uL, size = PARAMS_STRUCT_BYTES),
                ),
            ),
        ),
    )

    private fun createJfaBindGroup(label: String, srcIdsView: GPUTextureView): GPUBindGroup =
        device.createBindGroup(
            BindGroupDesc(
                label = label,
                layout = jfaBgl,
                entries = listOf(
                    BindGroupEntryDesc(binding = 0u, resource = seedTexView),
                    BindGroupEntryDesc(binding = 1u, resource = srcIdsView),
                    BindGroupEntryDesc(
                        binding = 2u,
                        resource = BufferBindingDesc(
                            buffer = paramsJfaBuf,
                            offset = 0uL,
                            size = PARAMS_STRUCT_BYTES,
                        ),
                    ),
                ),
            ),
        )

    private fun createShadeBindGroup(label: String, finalIdsView: GPUTextureView): GPUBindGroup =
        device.createBindGroup(
            BindGroupDesc(
                label = label,
                layout = shadeBgl,
                entries = listOf(
                    BindGroupEntryDesc(binding = 0u, resource = finalIdsView),
                    BindGroupEntryDesc(binding = 1u, resource = colorLookupTexView),
                    BindGroupEntryDesc(
                        binding = 2u,
                        resource = BufferBindingDesc(buffer = paramsCommonBuf, offset = 0uL, size = PARAMS_STRUCT_BYTES),
                    ),
                ),
            ),
        )

    private fun safeUnmap(buffer: GPUBuffer) {
        runCatching {
            buffer.unmap()
        }
    }

    override fun close() {
        if (isClosed) return
        isClosed = true

        for (slot in stagingPool.allSlots()) {
            if (slot.state == StagingSlotState.MAPPING || slot.state == StagingSlotState.MAPPED) {
                safeUnmap(slot.buffer.gpuBuffer)
            }
            runCatching { slot.buffer.gpuBuffer.close() }
            stagingPool.abortToIdle(slot)
        }

        runCatching { shadeBgB.close() }
        runCatching { shadeBgA.close() }
        runCatching { jfaBgBToA.close() }
        runCatching { jfaBgAToB.close() }
        runCatching { seedBg.close() }
        runCatching { clearBg.close() }

        runCatching { colorLookupTexView.close() }
        runCatching { colorLookupTex.close() }
        runCatching { seedTexView.close() }
        runCatching { seedTex.close() }

        runCatching { paramsJfaBuf.close() }
        runCatching { paramsCommonBuf.close() }

        runCatching { colorView.close() }
        runCatching { colorTex.close() }
        runCatching { idsBView.close() }
        runCatching { idsB.close() }
        runCatching { idsAView.close() }
        runCatching { idsA.close() }

        runCatching { shadePipeline.close() }
        runCatching { jfaPipeline.close() }
        runCatching { seedPipeline.close() }
        runCatching { clearPipeline.close() }

        runCatching { shadePipelineLayout.close() }
        runCatching { jfaPipelineLayout.close() }
        runCatching { seedPipelineLayout.close() }
        runCatching { clearPipelineLayout.close() }

        runCatching { shadeBgl.close() }
        runCatching { jfaBgl.close() }
        runCatching { seedBgl.close() }
        runCatching { clearBgl.close() }

        runCatching { shadeModule.close() }
        runCatching { jfaModule.close() }
        runCatching { seedModule.close() }
        runCatching { clearModule.close() }

        runCatching { session.close() }
    }

    companion object {
        internal suspend fun create(
            session: HeadlessGpuSession,
            config: VoronoiRenderConfig,
        ): WgpuVoronoiRenderer {
            val device = session.device
            val cleanup = mutableListOf<AutoCloseable>()
            fun <T : AutoCloseable> track(item: T): T {
                cleanup.add(item)
                return item
            }

            device.pushErrorScope(GPUErrorFilter.Validation)
            try {
                val clearModule = track(
                    device.createShaderModule(ShaderModuleDesc(label = "clear.wgsl", code = WgslShaders.CLEAR_WGSL)),
                )
                val seedModule = track(
                    device.createShaderModule(ShaderModuleDesc(label = "seed.wgsl", code = WgslShaders.SEED_WGSL)),
                )
                val jfaModule = track(
                    device.createShaderModule(ShaderModuleDesc(label = "jfa.wgsl", code = WgslShaders.JFA_WGSL)),
                )
                val shadeModule = track(
                    device.createShaderModule(ShaderModuleDesc(label = "shade.wgsl", code = WgslShaders.SHADE_WGSL)),
                )

                val clearBgl = track(
                    device.createBindGroupLayout(BindGroupLayoutDesc(label = "bgl_clear", entries = emptyList())),
                )
                val seedBgl = track(
                    device.createBindGroupLayout(
                        BindGroupLayoutDesc(
                            label = "bgl_seed",
                            entries = listOf(
                                BindGroupLayoutEntryDesc(
                                    binding = 0u,
                                    visibility = setOf(GPUShaderStage.Vertex),
                                    texture = TextureBindingLayoutDesc(
                                        sampleType = GPUTextureSampleType.UnfilterableFloat,
                                        viewDimension = GPUTextureViewDimension.TwoD,
                                    ),
                                ),
                                BindGroupLayoutEntryDesc(
                                    binding = 1u,
                                    visibility = setOf(GPUShaderStage.Vertex),
                                    buffer = BufferBindingLayoutDesc(
                                        type = GPUBufferBindingType.Uniform,
                                        hasDynamicOffset = false,
                                        minBindingSize = PARAMS_STRUCT_BYTES,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )
                val jfaBgl = track(
                    device.createBindGroupLayout(
                        BindGroupLayoutDesc(
                            label = "bgl_jfa",
                            entries = listOf(
                                BindGroupLayoutEntryDesc(
                                    binding = 0u,
                                    visibility = setOf(GPUShaderStage.Fragment),
                                    texture = TextureBindingLayoutDesc(
                                        sampleType = GPUTextureSampleType.UnfilterableFloat,
                                        viewDimension = GPUTextureViewDimension.TwoD,
                                    ),
                                ),
                                BindGroupLayoutEntryDesc(
                                    binding = 1u,
                                    visibility = setOf(GPUShaderStage.Fragment),
                                    texture = TextureBindingLayoutDesc(
                                        sampleType = GPUTextureSampleType.UnfilterableFloat,
                                        viewDimension = GPUTextureViewDimension.TwoD,
                                    ),
                                ),
                                BindGroupLayoutEntryDesc(
                                    binding = 2u,
                                    visibility = setOf(GPUShaderStage.Fragment),
                                    buffer = BufferBindingLayoutDesc(
                                        type = GPUBufferBindingType.Uniform,
                                        hasDynamicOffset = true,
                                        minBindingSize = PARAMS_STRUCT_BYTES,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )
                val shadeBgl = track(
                    device.createBindGroupLayout(
                        BindGroupLayoutDesc(
                            label = "bgl_shade",
                            entries = listOf(
                                BindGroupLayoutEntryDesc(
                                    binding = 0u,
                                    visibility = setOf(GPUShaderStage.Fragment),
                                    texture = TextureBindingLayoutDesc(
                                        sampleType = GPUTextureSampleType.UnfilterableFloat,
                                        viewDimension = GPUTextureViewDimension.TwoD,
                                    ),
                                ),
                                BindGroupLayoutEntryDesc(
                                    binding = 1u,
                                    visibility = setOf(GPUShaderStage.Fragment),
                                    texture = TextureBindingLayoutDesc(
                                        sampleType = GPUTextureSampleType.UnfilterableFloat,
                                        viewDimension = GPUTextureViewDimension.TwoD,
                                    ),
                                ),
                                BindGroupLayoutEntryDesc(
                                    binding = 2u,
                                    visibility = setOf(GPUShaderStage.Fragment),
                                    buffer = BufferBindingLayoutDesc(
                                        type = GPUBufferBindingType.Uniform,
                                        hasDynamicOffset = false,
                                        minBindingSize = PARAMS_STRUCT_BYTES,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )

                val clearPipelineLayout = track(
                    device.createPipelineLayout(PipelineLayoutDesc("pl_clear", listOf(clearBgl))),
                )
                val seedPipelineLayout = track(
                    device.createPipelineLayout(PipelineLayoutDesc("pl_seed", listOf(seedBgl))),
                )
                val jfaPipelineLayout = track(
                    device.createPipelineLayout(PipelineLayoutDesc("pl_jfa", listOf(jfaBgl))),
                )
                val shadePipelineLayout = track(
                    device.createPipelineLayout(PipelineLayoutDesc("pl_shade", listOf(shadeBgl))),
                )

                val rgbaTarget = listOf(ColorTargetStateDesc(format = GPUTextureFormat.RGBA8Unorm))
                val clearPipeline = track(
                    device.createRenderPipeline(
                        RenderPipelineDesc(
                            label = "clear_pipeline",
                            layout = clearPipelineLayout,
                            vertex = VertexStateDesc(module = clearModule),
                            primitive = PrimitiveStateDesc(topology = GPUPrimitiveTopology.TriangleStrip),
                            fragment = FragmentStateDesc(module = clearModule, targets = rgbaTarget),
                        ),
                    ),
                )
                val seedPipeline = track(
                    device.createRenderPipeline(
                        RenderPipelineDesc(
                            label = "seed_pipeline",
                            layout = seedPipelineLayout,
                            vertex = VertexStateDesc(module = seedModule),
                            primitive = PrimitiveStateDesc(topology = GPUPrimitiveTopology.PointList),
                            fragment = FragmentStateDesc(module = seedModule, targets = rgbaTarget),
                        ),
                    ),
                )
                val jfaPipeline = track(
                    device.createRenderPipeline(
                        RenderPipelineDesc(
                            label = "jfa_pipeline",
                            layout = jfaPipelineLayout,
                            vertex = VertexStateDesc(module = jfaModule),
                            primitive = PrimitiveStateDesc(topology = GPUPrimitiveTopology.TriangleStrip),
                            fragment = FragmentStateDesc(module = jfaModule, targets = rgbaTarget),
                        ),
                    ),
                )
                val shadePipeline = track(
                    device.createRenderPipeline(
                        RenderPipelineDesc(
                            label = "shade_pipeline",
                            layout = shadePipelineLayout,
                            vertex = VertexStateDesc(module = shadeModule),
                            primitive = PrimitiveStateDesc(topology = GPUPrimitiveTopology.TriangleStrip),
                            fragment = FragmentStateDesc(module = shadeModule, targets = rgbaTarget),
                        ),
                    ),
                )

                val extent = Extent3DDesc(config.width.toUInt(), config.height.toUInt(), 1u)
                val idsA = track(
                    device.createTexture(
                        TextureDesc(
                            label = "ids_a",
                            size = extent,
                            format = GPUTextureFormat.RGBA8Unorm,
                            usage = setOf(GPUTextureUsage.TextureBinding, GPUTextureUsage.RenderAttachment),
                        ),
                    ),
                )
                val idsAView = track(idsA.createView())
                val idsB = track(
                    device.createTexture(
                        TextureDesc(
                            label = "ids_b",
                            size = extent,
                            format = GPUTextureFormat.RGBA8Unorm,
                            usage = setOf(GPUTextureUsage.TextureBinding, GPUTextureUsage.RenderAttachment),
                        ),
                    ),
                )
                val idsBView = track(idsB.createView())
                val colorTex = track(
                    device.createTexture(
                        TextureDesc(
                            label = "color_tex",
                            size = extent,
                            format = GPUTextureFormat.RGBA8Unorm,
                            usage = setOf(GPUTextureUsage.RenderAttachment, GPUTextureUsage.CopySrc),
                        ),
                    ),
                )
                val colorView = track(colorTex.createView())

                val paramsCommonBuf = track(
                    device.createBuffer(
                        BufferDesc(
                            label = "params_common",
                            size = PARAMS_STRUCT_BYTES,
                            usage = setOf(GPUBufferUsage.Uniform, GPUBufferUsage.CopyDst),
                        ),
                    ),
                )

                val jfaSteps = computeJfaSteps(config.width, config.height)
                val uniformStride = max(256, device.limits.minUniformBufferOffsetAlignment.toInt())
                val jfaSlotCount = max(1, jfaSteps.size)
                val paramsJfaBuf = track(
                    device.createBuffer(
                        BufferDesc(
                            label = "params_jfa_dynamic",
                            size = (jfaSlotCount * uniformStride).toULong(),
                            usage = setOf(GPUBufferUsage.Uniform, GPUBufferUsage.CopyDst),
                        ),
                    ),
                )
                if (jfaSteps.isNotEmpty()) {
                    val intsPerSlot = uniformStride / 4
                    val initArray = IntArray(jfaSteps.size * intsPerSlot)
                    for (idx in jfaSteps.indices) {
                        val base = idx * intsPerSlot
                        initArray[base] = config.width
                        initArray[base + 1] = config.height
                        initArray[base + 2] = jfaSteps[idx]
                        initArray[base + 3] = 0
                    }
                    @Suppress("DEPRECATION")
                    device.queue.writeBuffer(paramsJfaBuf, 0uL, initArray)
                }

                val clearBg = track(
                    device.createBindGroup(
                        BindGroupDesc(label = "bg_clear", layout = clearBgl, entries = emptyList()),
                    ),
                )

                val stagingResources = List(config.stagingBufferCount) { idx ->
                    val gpuBuf = track(
                        device.createBuffer(
                            BufferDesc(
                                label = "staging_readback_$idx",
                                size = config.totalBytes.toULong(),
                                usage = setOf(GPUBufferUsage.CopyDst, GPUBufferUsage.MapRead),
                            ),
                        ),
                    )
                    StagingSlotResource(gpuBuf, ByteArray(config.totalBytes))
                }
                val stagingPool = StagingBufferPool(stagingResources)

                val validationError = device.popErrorScope().getOrThrow()
                check(validationError == null) {
                    "WgpuVoronoiRenderer validation error during init: $validationError"
                }

                return WgpuVoronoiRenderer(
                    session = session,
                    config = config,
                    clearModule = clearModule,
                    seedModule = seedModule,
                    jfaModule = jfaModule,
                    shadeModule = shadeModule,
                    clearBgl = clearBgl,
                    seedBgl = seedBgl,
                    jfaBgl = jfaBgl,
                    shadeBgl = shadeBgl,
                    clearPipelineLayout = clearPipelineLayout,
                    seedPipelineLayout = seedPipelineLayout,
                    jfaPipelineLayout = jfaPipelineLayout,
                    shadePipelineLayout = shadePipelineLayout,
                    clearPipeline = clearPipeline,
                    seedPipeline = seedPipeline,
                    jfaPipeline = jfaPipeline,
                    shadePipeline = shadePipeline,
                    idsA = idsA,
                    idsAView = idsAView,
                    idsB = idsB,
                    idsBView = idsBView,
                    colorTex = colorTex,
                    colorView = colorView,
                    paramsCommonBuf = paramsCommonBuf,
                    paramsJfaBuf = paramsJfaBuf,
                    jfaSteps = jfaSteps,
                    uniformStride = uniformStride,
                    clearBg = clearBg,
                    stagingPool = stagingPool,
                )
            } catch (t: Throwable) {
                runCatching { device.popErrorScope() }
                for (i in cleanup.lastIndex downTo 0) {
                    runCatching { cleanup[i].close() }
                }
                throw t
            }
        }
    }
}
