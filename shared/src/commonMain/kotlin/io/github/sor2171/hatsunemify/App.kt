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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import io.github.sor2171.hatsunemify.algo.ProgressMessage
import io.github.sor2171.hatsunemify.gpu.FrameMetrics
import io.github.sor2171.hatsunemify.gpu.MutableRgbaImageBitmap
import io.github.sor2171.hatsunemify.gpu.VoronoiRenderConfig
import io.github.sor2171.hatsunemify.gpu.createBestVoronoiRenderer
import io.github.sor2171.hatsunemify.gpu.createGpuDispatcher
import io.github.sor2171.hatsunemify.gpu.supportsPipelinedAsyncReadback
import io.github.sor2171.hatsunemify.model.Preset
import io.github.sor2171.hatsunemify.model.RgbImage
import io.github.sor2171.hatsunemify.model.SavedPreset
import io.github.sor2171.hatsunemify.model.WeightMap
import io.github.sor2171.hatsunemify.platform.GifExportConfig
import io.github.sor2171.hatsunemify.platform.PresetSummary
import io.github.sor2171.hatsunemify.platform.buildGifFileName
import io.github.sor2171.hatsunemify.platform.computeMorphFlow
import io.github.sor2171.hatsunemify.platform.exportMorphGif
import io.github.sor2171.hatsunemify.platform.rememberGifSaver
import io.github.sor2171.hatsunemify.platform.rememberPresetStorage
import io.github.sor2171.hatsunemify.resources.DefaultAssets
import io.github.sor2171.hatsunemify.sim.MorphSim
import io.github.sor2171.hatsunemify.ui.GenerationSettingsDialog
import io.github.sor2171.hatsunemify.ui.GifExportDialog
import io.github.sor2171.hatsunemify.ui.GifExportUiState
import io.github.sor2171.hatsunemify.ui.MorphProgressDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.random.Random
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
        val uiScope = rememberCoroutineScope()
        val presetStorage = rememberPresetStorage()
        val mutableBitmap = remember(renderConfig) {
            MutableRgbaImageBitmap(renderConfig.width, renderConfig.height)
        }
        val cpuReadbackBuffer = remember(renderConfig) {
            ByteArray(renderConfig.totalBytes)
        }
        val presetCache = remember { mutableStateMapOf<String, Preset>() }
        val builtInSummaries = remember {
            DefaultAssets.BUILT_IN_PRESET_NAMES.map { name ->
                PresetSummary(id = name, name = name, isBuiltIn = true)
            }
        }

        var initState by remember { mutableStateOf<RendererInitState>(RendererInitializing) }
        var customPresets by remember { mutableStateOf<List<PresetSummary>>(emptyList()) }
        var selectedSummary by remember { mutableStateOf(builtInSummaries.first()) }
        var activePreset by remember { mutableStateOf<Preset?>(null) }
        var sim by remember { mutableStateOf<MorphSim?>(null) }
        var isPlaying by remember { mutableStateOf(true) }
        var reversed by remember { mutableStateOf(false) }
        var frameVersion by remember { mutableLongStateOf(0L) }
        var renderTrigger by remember { mutableLongStateOf(0L) }
        var presetLoading by remember { mutableStateOf(false) }
        var telemetryText by remember { mutableStateOf("Initializing GPU JFA renderer...") }
        var renderJob by remember { mutableStateOf<Job?>(null) }

        var defaultTarget by remember { mutableStateOf<RgbImage?>(null) }
        var defaultWeights by remember { mutableStateOf<WeightMap?>(null) }
        var showSettingsDialog by remember { mutableStateOf(false) }
        var generationJob by remember { mutableStateOf<Job?>(null) }
        var generatingName by remember { mutableStateOf("") }
        var generationProgress by remember { mutableFloatStateOf(0f) }
        var generationPreview by remember { mutableStateOf<RgbImage?>(null) }
        var errorBanner by remember { mutableStateOf<String?>(null) }
        var customIdCounter by remember { mutableIntStateOf(0) }

        var gifExportState by remember { mutableStateOf<GifExportUiState>(GifExportUiState.Idle) }
        var gifExportJob by remember { mutableStateOf<Job?>(null) }
        val isExportingGif = gifExportState is GifExportUiState.Encoding
        val gifSaver = rememberGifSaver(
            onSaved = { location ->
                val current = gifExportState
                if (current is GifExportUiState.Ready) {
                    gifExportState = current.copy(savedMessage = location)
                }
            },
            onError = { message ->
                errorBanner = message
            },
        )

        val allPresetSummaries = remember(builtInSummaries, customPresets) {
            builtInSummaries + customPresets
        }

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

        // Load saved custom preset summaries on startup
        LaunchedEffect(presetStorage) {
            runCatching {
                presetStorage.listCustomPresets()
            }.onSuccess { loaded ->
                customPresets = loaded
            }.onFailure { err ->
                errorBanner = "Failed to load saved presets: ${err.message ?: err::class.simpleName}"
            }
        }

        // Lazily load default target & weights when settings dialog opens
        LaunchedEffect(showSettingsDialog) {
            if (showSettingsDialog && (defaultTarget == null || defaultWeights == null)) {
                runCatching {
                    val target = defaultTarget ?: DefaultAssets.loadDefaultTarget()
                    val weights = defaultWeights ?: DefaultAssets.loadDefaultWeights()
                    defaultTarget = target
                    defaultWeights = weights
                }.onFailure { err ->
                    errorBanner = "Failed to load default target: ${err.message ?: err::class.simpleName}"
                }
            }
        }

        // Initialize headless GPU Voronoi renderer once on gpuDispatcher (WebGPU with WebGL2 fallback on Web)
        LaunchedEffect(renderConfig) {
            try {
                val created = withContext(gpuDispatcher) {
                    createBestVoronoiRenderer(renderConfig)
                }
                initState = if (created == null) {
                    RendererUnavailable(
                        "Neither WebGPU nor WebGL2 graphics backend is available on this browser or device.",
                    )
                } else {
                    RendererReady(created)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                initState = RendererUnavailable(
                    t.message ?: t::class.simpleName ?: "Unknown GPU renderer error",
                )
            }
        }

        // Cancel active GPU & morph compute work before closing renderer & bitmap
        DisposableEffect(Unit) {
            onDispose {
                disposedRef[0] = true
                generationJob?.cancel()
                gifExportJob?.cancel()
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
        LaunchedEffect(initState, selectedSummary) {
            val ready = initState as? RendererReady ?: return@LaunchedEffect
            presetLoading = true
            try {
                val key = selectedSummary.cacheKey()
                val preset = presetCache[key] ?: run {
                    val loaded = if (selectedSummary.isBuiltIn) {
                        DefaultAssets.loadBuiltInPreset(selectedSummary.id)
                    } else {
                        presetStorage.loadCustomPreset(selectedSummary.id)?.preset
                            ?: error("Saved preset '${selectedSummary.name}' could not be loaded.")
                    }
                    presetCache[key] = loaded
                    loaded
                }
                val newSim = MorphSim.fromPreset(preset)
                if (reversed) {
                    newSim.preparePlay(reverse = true)
                }
                withContext(gpuDispatcher) {
                    ready.renderer.uploadColors(newSim.colors, newSim.cellCount)
                }
                activePreset = preset
                sim = newSim
                renderTrigger++
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                telemetryText = "Preset load failed: ${t.message ?: t::class.simpleName}"
                errorBanner = telemetryText
            } finally {
                presetLoading = false
            }
        }

        // Animation & async readback loop (paused while exporting GIF)
        LaunchedEffect(initState, sim, isExportingGif) {
            if (isExportingGif) return@LaunchedEffect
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
                    append(renderer.backendName)
                    append(" | ")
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
                // Top bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Hatsunemify",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            onClick = { showSettingsDialog = true },
                            enabled = generationJob == null && gifExportState == GifExportUiState.Idle,
                        ) {
                            Text("+ New Morph")
                        }
                        OutlinedButton(
                            onClick = {
                                val ready = initState as? RendererReady ?: return@OutlinedButton
                                val preset = activePreset ?: return@OutlinedButton
                                val exportReversed = reversed
                                val config = GifExportConfig()
                                gifExportState = GifExportUiState.Encoding(0, config.totalFrames)
                                gifExportJob = uiScope.launch {
                                    try {
                                        val activeRenderJob = renderJob
                                        renderJob = null
                                        activeRenderJob?.cancelAndJoin()
                                        if (supportsPipelinedAsyncReadback) {
                                            delay(50)
                                        }
                                        val bytes = exportMorphGif(
                                            preset = preset,
                                            reversed = exportReversed,
                                            renderer = ready.renderer,
                                            gpuDispatcher = gpuDispatcher,
                                            config = config,
                                            onProgress = { current, total ->
                                                gifExportState = GifExportUiState.Encoding(current, total)
                                            },
                                        )
                                        gifExportState = GifExportUiState.Ready(
                                            fileName = buildGifFileName(preset.inner.name, exportReversed),
                                            bytes = bytes,
                                        )
                                    } catch (ce: CancellationException) {
                                        gifExportState = GifExportUiState.Idle
                                        throw ce
                                    } catch (t: Throwable) {
                                        gifExportState = GifExportUiState.Error(
                                            t.message ?: t::class.simpleName ?: "Unknown GIF export error",
                                        )
                                    } finally {
                                        gifExportJob = null
                                    }
                                }
                            },
                            enabled = initState is RendererReady &&
                                activePreset != null &&
                                sim != null &&
                                !presetLoading &&
                                generationJob == null &&
                                gifExportState == GifExportUiState.Idle,
                        ) {
                            Text(if (reversed) "Save Reverse GIF" else "Save GIF")
                        }
                        if (!selectedSummary.isBuiltIn) {
                            OutlinedButton(
                                onClick = {
                                    val toDelete = selectedSummary
                                    uiScope.launch {
                                        runCatching {
                                            presetStorage.deleteCustomPreset(toDelete.id)
                                            presetCache.remove(toDelete.cacheKey())
                                            customPresets = customPresets.filterNot { it.id == toDelete.id }
                                            selectedSummary = builtInSummaries.first()
                                        }.onFailure { err ->
                                            errorBanner = "Delete failed: ${err.message ?: err::class.simpleName}"
                                        }
                                    }
                                },
                                enabled = !presetLoading &&
                                    generationJob == null &&
                                    gifExportState == GifExportUiState.Idle,
                            ) {
                                Text("Delete")
                            }
                        }
                    }
                }

                if (errorBanner != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = errorBanner!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { errorBanner = null }) {
                                Text("Dismiss")
                            }
                        }
                    }
                }

                // Preset selector row (built-ins + saved custom presets, lazy loaded on demand)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    for (summary in allPresetSummaries) {
                        val selected = summary == selectedSummary
                        val enabled = !presetLoading &&
                            generationJob == null &&
                            gifExportState == GifExportUiState.Idle
                        if (selected) {
                            Button(
                                onClick = {},
                                enabled = enabled,
                            ) {
                                Text(summary.name)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { selectedSummary = summary },
                                enabled = enabled,
                            ) {
                                Text(summary.name)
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
                                        text = "Graphics Renderer Unavailable",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Text(
                                        text = "${state.reason}\nPlease use a browser or device with WebGPU or WebGL2 enabled.",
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
                        enabled = sim != null && !presetLoading && !isExportingGif,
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
                        enabled = sim != null && !presetLoading && !isExportingGif,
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
                        enabled = sim != null && !presetLoading && !isExportingGif,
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

        if (showSettingsDialog) {
            GenerationSettingsDialog(
                defaultTarget = defaultTarget,
                onDismiss = { showSettingsDialog = false },
                onGenerate = { sourceImage, settings ->
                    showSettingsDialog = false
                    generatingName = settings.name
                    generationProgress = 0f
                    generationPreview = null
                    errorBanner = null

                    generationJob = uiScope.launch {
                        try {
                            val dTarget = defaultTarget ?: DefaultAssets.loadDefaultTarget().also {
                                defaultTarget = it
                            }
                            val dWeights = defaultWeights ?: DefaultAssets.loadDefaultWeights().also {
                                defaultWeights = it
                            }
                            val resolved = withContext(Dispatchers.Default) {
                                settings.resolveImages(sourceImage, dTarget, dWeights)
                            }
                            computeMorphFlow(resolved, settings).collect { msg ->
                                when (msg) {
                                    is ProgressMessage.Progress -> {
                                        generationProgress = msg.fraction
                                    }
                                    is ProgressMessage.Preview -> {
                                        generationPreview = RgbImage(msg.width, msg.height, msg.rgb)
                                    }
                                    is ProgressMessage.Done -> {
                                        val newId = "morph_${++customIdCounter}_${Random.nextInt(100000, 999999)}"
                                        val saved = SavedPreset(id = newId, preset = msg.preset)
                                        presetStorage.saveCustomPreset(saved)
                                        val summary = PresetSummary(
                                            id = newId,
                                            name = msg.preset.inner.name,
                                            isBuiltIn = false,
                                        )
                                        presetCache[summary.cacheKey()] = msg.preset
                                        customPresets = listOf(summary) + customPresets.filterNot { it.id == newId }
                                        isPlaying = true
                                        selectedSummary = summary
                                    }
                                    ProgressMessage.Cancelled -> Unit
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            errorBanner = "Morph generation failed: ${t.message ?: t::class.simpleName}"
                        } finally {
                            generationJob = null
                            generationPreview = null
                        }
                    }
                },
            )
        }

        if (generationJob != null) {
            MorphProgressDialog(
                presetName = generatingName,
                progressFraction = generationProgress,
                previewImage = generationPreview,
                onCancel = {
                    generationJob?.cancel()
                },
            )
        }

        GifExportDialog(
            state = gifExportState,
            onCancel = {
                gifExportJob?.cancel()
            },
            onSave = { fileName, bytes ->
                gifSaver.save(fileName, bytes)
            },
            onDismiss = {
                gifExportState = GifExportUiState.Idle
            },
        )
    }
}

private fun PresetSummary.cacheKey(): String =
    if (isBuiltIn) "builtin:$id" else "custom:$id"

private fun formatTenths(value: Double): String {
    val scaled = (value * 10.0).roundToInt()
    val whole = scaled / 10
    val frac = kotlin.math.abs(scaled % 10)
    return "$whole.$frac"
}
