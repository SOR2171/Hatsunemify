package io.github.sor2171.hatsunemify

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.sor2171.hatsunemify.gpu.FrameMetrics
import io.github.sor2171.hatsunemify.gpu.MutableRgbaImageBitmap
import io.github.sor2171.hatsunemify.gpu.VoronoiRenderConfig
import io.github.sor2171.hatsunemify.gpu.createGpuDispatcher
import io.github.sor2171.hatsunemify.gpu.createWgpuVoronoiRenderer
import io.github.sor2171.hatsunemify.gpu.supportsPipelinedAsyncReadback
import io.github.sor2171.hatsunemify.model.Preset
import io.github.sor2171.hatsunemify.resources.DefaultAssets
import io.github.sor2171.hatsunemify.sim.MorphSim
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.time.TimeSource

@Composable
@Preview
fun App() {
    MaterialTheme {
        val renderConfig = remember {
            VoronoiRenderConfig(width = 512, height = 512, stagingBufferCount = 2)
        }
        val gpuDispatcher = remember { createGpuDispatcher() }
        val gpuScope = remember(gpuDispatcher) {
            CoroutineScope(SupervisorJob() + gpuDispatcher)
        }
        val mutableBitmap = remember(renderConfig) {
            MutableRgbaImageBitmap(renderConfig.width, renderConfig.height)
        }
        val cpuReadbackBuffer = remember(renderConfig) {
            ByteArray(renderConfig.totalBytes)
        }
        val presetCache = remember { mutableStateMapOf<String, Preset>() }

        var initState by remember { mutableStateOf<RendererInitState>(RendererInitializing) }
        var selectedPresetName by remember {
            mutableStateOf(DefaultAssets.BUILT_IN_PRESET_NAMES.first())
        }
        var sim by remember { mutableStateOf<MorphSim?>(null) }
        var isPlaying by remember { mutableStateOf(true) }
        var reversed by remember { mutableStateOf(false) }
        var frameVersion by remember { mutableLongStateOf(0L) }
        var renderTrigger by remember { mutableLongStateOf(0L) }
        var presetLoading by remember { mutableStateOf(false) }
        var telemetryText by remember { mutableStateOf("Initializing WebGPU JFA renderer...") }
        var renderJob by remember { mutableStateOf<Job?>(null) }

        val disposedRef = remember { booleanArrayOf(false) }
        val posSnapshotPool = remember { ArrayDeque<FloatArray>(4) }
        var lastSnapshotSize by remember { mutableStateOf(0) }

        fun acquirePositionSnapshot(source: FloatArray): FloatArray {
            if (lastSnapshotSize != source.size) {
                posSnapshotPool.clear()
                lastSnapshotSize = source.size
            }
            val reusable = posSnapshotPool.removeFirstOrNull()
            val target = if (reusable != null && reusable.size == source.size) {
                reusable
            } else {
                FloatArray(source.size)
            }
            source.copyInto(target)
            return target
        }

        fun releasePositionSnapshot(buffer: FloatArray) {
            if (buffer.size == lastSnapshotSize && posSnapshotPool.size < 4) {
                posSnapshotPool.addLast(buffer)
            }
        }

        // Initialize headless WebGPU Voronoi renderer once on gpuDispatcher
        LaunchedEffect(renderConfig) {
            try {
                val created = withContext(gpuDispatcher) {
                    createWgpuVoronoiRenderer(renderConfig)
                }
                initState = if (created == null) {
                    RendererUnavailable(
                        "WebGPU adapter is unavailable on this browser or device.",
                    )
                } else {
                    RendererReady(created)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                initState = RendererUnavailable(
                    t.message ?: t::class.simpleName ?: "Unknown WebGPU error",
                )
            }
        }

        // Cancel active GPU work before closing renderer & bitmap
        DisposableEffect(Unit) {
            onDispose {
                disposedRef[0] = true
                val currentJob = renderJob
                val activeRenderer = (initState as? RendererReady)?.renderer
                CoroutineScope(gpuDispatcher).launch {
                    currentJob?.cancelAndJoin()
                    activeRenderer?.close()
                    gpuScope.cancel()
                }
                mutableBitmap.close()
            }
        }

        // Lazy single-preset loading: only decode and upload the selected preset
        LaunchedEffect(initState, selectedPresetName) {
            val ready = initState as? RendererReady ?: return@LaunchedEffect
            presetLoading = true
            try {
                val preset = presetCache[selectedPresetName]
                    ?: DefaultAssets.loadBuiltInPreset(selectedPresetName).also { loaded ->
                        presetCache[selectedPresetName] = loaded
                    }
                val newSim = MorphSim.fromPreset(preset)
                if (reversed) {
                    newSim.preparePlay(reverse = true)
                }
                withContext(gpuDispatcher) {
                    ready.renderer.uploadColors(newSim.colors, newSim.cellCount)
                }
                sim = newSim
                renderTrigger++
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                telemetryText = "Preset load failed: ${t.message ?: t::class.simpleName}"
            } finally {
                presetLoading = false
            }
        }

        // Animation & async readback loop
        LaunchedEffect(initState, sim) {
            val ready = initState as? RendererReady ?: return@LaunchedEffect
            val activeSim = sim ?: return@LaunchedEffect
            val renderer = ready.renderer

            var prevFrameNanos = 0L
            var physicsAccumulator = 0.0
            var needsRender = true
            var lastSeenTrigger = renderTrigger
            var inFlightSyncReadback = false

            var avgRenderMs = 0.0
            var avgReadbackMs = 0.0
            var fps = 0.0
            var lastTelemetryMark = TimeSource.Monotonic.markNow()
            var presentedSinceMark = 0

            fun recordMetrics(metrics: FrameMetrics) {
                val alpha = 0.18
                avgRenderMs = if (avgRenderMs == 0.0) {
                    metrics.renderAndReadbackMs
                } else {
                    avgRenderMs * (1.0 - alpha) + metrics.renderAndReadbackMs * alpha
                }
                avgReadbackMs = if (avgReadbackMs == 0.0) {
                    metrics.readbackOnlyMs
                } else {
                    avgReadbackMs * (1.0 - alpha) + metrics.readbackOnlyMs * alpha
                }
                presentedSinceMark++
                val elapsedMs = lastTelemetryMark.elapsedNow().inWholeNanoseconds / 1_000_000.0
                if (elapsedMs >= 250.0) {
                    fps = presentedSinceMark * 1000.0 / elapsedMs
                    presentedSinceMark = 0
                    lastTelemetryMark = TimeSource.Monotonic.markNow()
                }
                telemetryText = buildString {
                    append(renderConfig.width)
                    append('x')
                    append(renderConfig.height)
                    append(" | total ")
                    append(formatTenths(avgRenderMs))
                    append(" ms | readback ")
                    append(formatTenths(avgReadbackMs))
                    append(" ms | ")
                    append(formatTenths(fps))
                    append(" FPS | dropped ")
                    append(metrics.droppedReadbackFrames)
                }
            }

            while (isActive) {
                withFrameNanos { frameNanos ->
                    if (prevFrameNanos == 0L) {
                        prevFrameNanos = frameNanos
                    }
                    val dtSec = ((frameNanos - prevFrameNanos) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                    prevFrameNanos = frameNanos

                    if (lastSeenTrigger != renderTrigger) {
                        lastSeenTrigger = renderTrigger
                        needsRender = true
                    }

                    if (isPlaying) {
                        physicsAccumulator += dtSec
                        var steps = 0
                        val fixedStep = 1.0 / 60.0
                        while (physicsAccumulator >= fixedStep && steps < 2) {
                            activeSim.update()
                            physicsAccumulator -= fixedStep
                            steps++
                            needsRender = true
                        }
                        if (physicsAccumulator >= fixedStep) {
                            physicsAccumulator = 0.0
                        }
                    } else {
                        physicsAccumulator = 0.0
                    }

                    if (needsRender) {
                        if (supportsPipelinedAsyncReadback) {
                            val snapshot = acquirePositionSnapshot(activeSim.positions)
                            val submitted = renderer.trySubmitFrame(
                                positions = snapshot,
                                logicalSize = activeSim.logicalSize,
                                readbackScope = gpuScope,
                                onFrameReady = { rgba, metrics ->
                                    releasePositionSnapshot(snapshot)
                                    if (!disposedRef[0]) {
                                        mutableBitmap.updateFromRgba(rgba)
                                        frameVersion++
                                        recordMetrics(metrics)
                                    }
                                },
                                onError = { err ->
                                    releasePositionSnapshot(snapshot)
                                    telemetryText = "Render error: ${err.message ?: err::class.simpleName}"
                                },
                            )
                            if (submitted) {
                                needsRender = false
                            } else {
                                releasePositionSnapshot(snapshot)
                            }
                        } else if (!inFlightSyncReadback) {
                            inFlightSyncReadback = true
                            needsRender = false
                            val snapshot = acquirePositionSnapshot(activeSim.positions)
                            renderJob = gpuScope.launch {
                                try {
                                    val metrics = renderer.renderFrameToRgba(
                                        positions = snapshot,
                                        logicalSize = activeSim.logicalSize,
                                        destination = cpuReadbackBuffer,
                                    )
                                    withContext(Dispatchers.Main) {
                                        releasePositionSnapshot(snapshot)
                                        if (!disposedRef[0]) {
                                            mutableBitmap.updateFromRgba(cpuReadbackBuffer)
                                            frameVersion++
                                            recordMetrics(metrics)
                                        }
                                        inFlightSyncReadback = false
                                    }
                                } catch (ce: CancellationException) {
                                    withContext(Dispatchers.Main) {
                                        releasePositionSnapshot(snapshot)
                                        inFlightSyncReadback = false
                                    }
                                    throw ce
                                } catch (t: Throwable) {
                                    withContext(Dispatchers.Main) {
                                        releasePositionSnapshot(snapshot)
                                        telemetryText = "Render error: ${t.message ?: t::class.simpleName}"
                                        inFlightSyncReadback = false
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .safeContentPadding()
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Hatsunemify",
                    style = MaterialTheme.typography.headlineSmall,
                )

                // Preset selector row (lazy loads selected preset on demand)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    for (presetName in DefaultAssets.BUILT_IN_PRESET_NAMES) {
                        val selected = presetName == selectedPresetName
                        if (selected) {
                            Button(
                                onClick = {},
                                enabled = !presetLoading,
                            ) {
                                Text(presetName)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { selectedPresetName = presetName },
                                enabled = !presetLoading,
                            ) {
                                Text(presetName)
                            }
                        }
                    }
                }

                // Morph Canvas Stage
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    when (val state = initState) {
                        RendererInitializing -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Initializing WebGPU JFA pipeline...",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        is RendererUnavailable -> {
                            Card(
                                modifier = Modifier.padding(20.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "WebGPU Unavailable",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Text(
                                        text = state.reason,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }
                        is RendererReady -> {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val version = frameVersion
                                if (version > 0L) {
                                    drawImage(
                                        image = mutableBitmap.imageBitmap,
                                        dstSize = IntSize(
                                            width = size.width.toInt().coerceAtLeast(1),
                                            height = size.height.toInt().coerceAtLeast(1),
                                        ),
                                        filterQuality = FilterQuality.Low,
                                    )
                                }
                            }
                        }
                    }
                }

                // Playback controls
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { isPlaying = !isPlaying },
                        enabled = sim != null && !presetLoading,
                    ) {
                        Text(if (isPlaying) "Pause" else "Play")
                    }

                    FilledTonalButton(
                        onClick = {
                            sim?.let {
                                it.reset(reversed)
                                renderTrigger++
                            }
                        },
                        enabled = sim != null && !presetLoading,
                    ) {
                        Text("Replay")
                    }

                    FilledTonalButton(
                        onClick = {
                            sim?.let {
                                reversed = !reversed
                                it.switch()
                                renderTrigger++
                            }
                        },
                        enabled = sim != null && !presetLoading,
                        colors = if (reversed) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                    ) {
                        Text(if (reversed) "Reverse: ON" else "Reverse: OFF")
                    }
                }

                Text(
                    text = telemetryText,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

private fun formatTenths(value: Double): String {
    val scaled = (value * 10.0).roundToInt()
    val whole = scaled / 10
    val frac = kotlin.math.abs(scaled % 10)
    return "$whole.$frac"
}
