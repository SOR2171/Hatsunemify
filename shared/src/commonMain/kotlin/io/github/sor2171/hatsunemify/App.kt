package io.github.sor2171.hatsunemify

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import io.github.sor2171.hatsunemify.ui.GalleryColors
import io.github.sor2171.hatsunemify.ui.GenerationSettingsDialog
import io.github.sor2171.hatsunemify.ui.GifExportDialog
import io.github.sor2171.hatsunemify.ui.GifExportUiState
import io.github.sor2171.hatsunemify.ui.HatsunemifyIcons
import io.github.sor2171.hatsunemify.ui.HatsunemifyTheme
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
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

@Composable
@Preview
fun App() {
    HatsunemifyTheme {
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
        var shortTelemetry by remember { mutableStateOf("Initializing...") }
        var showTelemetryMenu by remember { mutableStateOf(false) }
        var renderJob by remember { mutableStateOf<Job?>(null) }

        var defaultTarget by remember { mutableStateOf<RgbImage?>(null) }
        var defaultWeights by remember { mutableStateOf<WeightMap?>(null) }
        var showSettingsDialog by remember { mutableStateOf(false) }
        var pendingDeletePreset by remember { mutableStateOf<PresetSummary?>(null) }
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
        var lastSnapshotSize by remember { mutableIntStateOf(0) }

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

        fun startGifExport() {
            val ready = initState as? RendererReady ?: return
            val preset = activePreset ?: return
            val exportReversed = reversed
            val config = GifExportConfig()
            gifExportState = GifExportUiState.Encoding(0, config.totalFrames)
            gifExportJob = uiScope.launch {
                try {
                    val activeRenderJob = renderJob
                    renderJob = null
                    activeRenderJob?.cancelAndJoin()
                    if (supportsPipelinedAsyncReadback) {
                        delay(50.milliseconds)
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
        }

        val controlsEnabled = !presetLoading &&
                generationJob == null &&
                gifExportState == GifExportUiState.Idle

        val canExportGif = initState is RendererReady &&
                activePreset != null &&
                sim != null &&
                controlsEnabled

        val canControlPlayback = sim != null && !presetLoading && !isExportingGif

        // Load saved custom preset summaries on startup
        LaunchedEffect(presetStorage) {
            runCatching {
                presetStorage.listCustomPresets()
            }.onSuccess { loaded ->
                customPresets = loaded
            }.onFailure { err ->
                errorBanner =
                    "Failed to load saved presets: ${err.message ?: err::class.simpleName}"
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
                    errorBanner =
                        "Failed to load default target: ${err.message ?: err::class.simpleName}"
                }
            }
        }

        // Initialize headless GPU Voronoi renderer once on gpuDispatcher
        LaunchedEffect(renderConfig) {
            try {
                val created = withContext(gpuDispatcher) {
                    createBestVoronoiRenderer(renderConfig)
                }
                initState = if (created == null) {
                    shortTelemetry = "Renderer N/A"
                    RendererUnavailable(
                        "Neither WebGPU nor WebGL2 graphics backend is available on this browser or device.",
                    )
                } else {
                    shortTelemetry = created.backendName
                    RendererReady(created)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                shortTelemetry = "Init Error"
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

        // Lazy single-preset loading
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
                shortTelemetry = "${renderer.backendName} · ${fps.roundToInt()} FPS"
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
                                    telemetryText =
                                        "Render error: ${err.message ?: err::class.simpleName}"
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
                                        telemetryText =
                                            "Render error: ${t.message ?: t::class.simpleName}"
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
            BoxWithConstraints(
                modifier = Modifier
                    .safeContentPadding()
                    .fillMaxSize(),
            ) {
                val isWide = maxWidth >= 820.dp

                if (isWide) {
                    // Wide Gallery Layout (Desktop / Web)
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        // Left Gallery Stage
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BrandHeader()
                                TelemetryBadge(
                                    shortText = shortTelemetry,
                                    fullText = telemetryText,
                                    expanded = showTelemetryMenu,
                                    onToggle = { showTelemetryMenu = !showTelemetryMenu },
                                    onDismiss = { showTelemetryMenu = false },
                                )
                            }

                            if (errorBanner != null) {
                                ErrorBannerCard(
                                    message = errorBanner!!,
                                    onDismiss = { errorBanner = null },
                                )
                            }

                            GalleryCanvasFrame(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                maxSideDp = 620,
                                initState = initState,
                                mutableBitmap = mutableBitmap,
                                frameVersion = frameVersion,
                                presetLoading = presetLoading,
                                isPlaying = isPlaying,
                                canTogglePlayback = canControlPlayback,
                                onTogglePlayback = { isPlaying = !isPlaying },
                            )

                            PlaybackCapsuleDock(
                                isPlaying = isPlaying,
                                reversed = reversed,
                                enabled = canControlPlayback,
                                onPlayPause = { isPlaying = !isPlaying },
                                onReplay = {
                                    sim?.let {
                                        it.reset(reversed)
                                        renderTrigger++
                                    }
                                },
                                onToggleReverse = {
                                    sim?.let {
                                        reversed = !reversed
                                        it.switch()
                                        renderTrigger++
                                    }
                                },
                            )
                        }

                        // Right Gallery Sidebar Panel
                        Surface(
                            modifier = Modifier
                                .width(304.dp)
                                .fillMaxHeight(),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 2.dp,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Button(
                                    onClick = { showSettingsDialog = true },
                                    enabled = generationJob == null && gifExportState == GifExportUiState.Idle,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Icon(
                                        imageVector = HatsunemifyIcons.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "New Morph",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Presets",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                    ) {
                                        Text(
                                            text = "${allPresetSummaries.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(
                                                horizontal = 8.dp,
                                                vertical = 2.dp
                                            ),
                                        )
                                    }
                                }

                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(
                                        items = allPresetSummaries,
                                        key = { it.cacheKey() },
                                    ) { summary ->
                                        PresetSidebarCard(
                                            summary = summary,
                                            selected = summary == selectedSummary,
                                            enabled = controlsEnabled,
                                            onSelect = { selectedSummary = summary },
                                            onRequestDelete = { pendingDeletePreset = summary },
                                        )
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                FilledTonalButton(
                                    onClick = { startGifExport() },
                                    enabled = canExportGif,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Icon(
                                        imageVector = HatsunemifyIcons.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (reversed) "Save Reverse GIF" else "Save GIF",
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Compact Portrait Layout (Android / Narrow Web)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BrandHeader(compact = true)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilledTonalButton(
                                    onClick = { showSettingsDialog = true },
                                    enabled = generationJob == null && gifExportState == GifExportUiState.Idle,
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 8.dp
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(
                                        imageVector = HatsunemifyIcons.Add,
                                        contentDescription = "New Morph",
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("New", style = MaterialTheme.typography.labelLarge)
                                }
                                OutlinedButton(
                                    onClick = { startGifExport() },
                                    enabled = canExportGif,
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 8.dp
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant
                                    ),
                                ) {
                                    Icon(
                                        imageVector = HatsunemifyIcons.Download,
                                        contentDescription = "Save GIF",
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("GIF", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }

                        if (errorBanner != null) {
                            ErrorBannerCard(
                                message = errorBanner!!,
                                onDismiss = { errorBanner = null },
                            )
                        }

                        GalleryCanvasFrame(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            maxSideDp = 520,
                            initState = initState,
                            mutableBitmap = mutableBitmap,
                            frameVersion = frameVersion,
                            presetLoading = presetLoading,
                            isPlaying = isPlaying,
                            canTogglePlayback = canControlPlayback,
                            onTogglePlayback = { isPlaying = !isPlaying },
                        )

                        PlaybackCapsuleDock(
                            isPlaying = isPlaying,
                            reversed = reversed,
                            enabled = canControlPlayback,
                            onPlayPause = { isPlaying = !isPlaying },
                            onReplay = {
                                sim?.let {
                                    it.reset(reversed)
                                    renderTrigger++
                                }
                            },
                            onToggleReverse = {
                                sim?.let {
                                    reversed = !reversed
                                    it.switch()
                                    renderTrigger++
                                }
                            },
                        )

                        // Bottom horizontal preset gallery strip
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Presets",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TelemetryBadge(
                                    shortText = shortTelemetry,
                                    fullText = telemetryText,
                                    expanded = showTelemetryMenu,
                                    onToggle = { showTelemetryMenu = !showTelemetryMenu },
                                    onDismiss = { showTelemetryMenu = false },
                                )
                            }

                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(
                                    items = allPresetSummaries,
                                    key = { it.cacheKey() },
                                ) { summary ->
                                    PresetChipCard(
                                        summary = summary,
                                        selected = summary == selectedSummary,
                                        enabled = controlsEnabled,
                                        onSelect = { selectedSummary = summary },
                                        onRequestDelete = { pendingDeletePreset = summary },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Delete confirmation dialog
        val deleteTarget = pendingDeletePreset
        if (deleteTarget != null) {
            AlertDialog(
                onDismissRequest = { pendingDeletePreset = null },
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = "Delete Preset?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                text = {
                    Text(
                        text = "Remove \"${deleteTarget.name}\" from saved presets? This cannot be undone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            pendingDeletePreset = null
                            uiScope.launch {
                                runCatching {
                                    presetStorage.deleteCustomPreset(deleteTarget.id)
                                    presetCache.remove(deleteTarget.cacheKey())
                                    customPresets =
                                        customPresets.filterNot { it.id == deleteTarget.id }
                                    if (selectedSummary.id == deleteTarget.id && !selectedSummary.isBuiltIn) {
                                        selectedSummary = builtInSummaries.first()
                                    }
                                }.onFailure { err ->
                                    errorBanner =
                                        "Delete failed: ${err.message ?: err::class.simpleName}"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeletePreset = null }) {
                        Text("Cancel")
                    }
                },
            )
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
                            val dWeights =
                                defaultWeights ?: DefaultAssets.loadDefaultWeights().also {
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
                                        val newId = "morph_${++customIdCounter}_${
                                            Random.nextInt(
                                                100000,
                                                999999
                                            )
                                        }"
                                        val saved = SavedPreset(id = newId, preset = msg.preset)
                                        presetStorage.saveCustomPreset(saved)
                                        val summary = PresetSummary(
                                            id = newId,
                                            name = msg.preset.inner.name,
                                            isBuiltIn = false,
                                        )
                                        presetCache[summary.cacheKey()] = msg.preset
                                        customPresets =
                                            listOf(summary) + customPresets.filterNot { it.id == newId }
                                        isPlaying = true
                                        selectedSummary = summary
                                    }

                                    ProgressMessage.Cancelled -> Unit
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            errorBanner =
                                "Morph generation failed: ${t.message ?: t::class.simpleName}"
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

@Composable
private fun BrandHeader(compact: Boolean = false) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(if (compact) 32.dp else 36.dp),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, GalleryColors.MikuAqua.copy(alpha = 0.6f)),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "H",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Column {
            Text(
                text = "Hatsunemify",
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (!compact) {
                Text(
                    text = "Particle Morph Gallery",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TelemetryBadge(
    shortText: String,
    fullText: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box {
        Surface(
            onClick = onToggle,
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(GalleryColors.MikuTeal),
                )
                Text(
                    text = shortText,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Renderer Telemetry",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = fullText,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GalleryCanvasFrame(
    modifier: Modifier,
    maxSideDp: Int,
    initState: RendererInitState,
    mutableBitmap: MutableRgbaImageBitmap,
    frameVersion: Long,
    presetLoading: Boolean,
    isPlaying: Boolean,
    canTogglePlayback: Boolean,
    onTogglePlayback: () -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val frameSide = minOf(maxWidth, maxHeight, maxSideDp.dp).coerceAtLeast(160.dp)
        Surface(
            modifier = Modifier.size(frameSide),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 3.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(GalleryColors.DarkStage)
                    .clickable(enabled = canTogglePlayback) { onTogglePlayback() },
                contentAlignment = Alignment.Center,
            ) {
                when (initState) {
                    RendererInitializing -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(color = GalleryColors.MikuAqua)
                            Text(
                                text = "Initializing GPU JFA pipeline...",
                                color = Color.White.copy(alpha = 0.88f),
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
                                    text = "${initState.reason}\nPlease use a browser or device with WebGPU or WebGL2 enabled.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }

                    is RendererReady -> {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (frameVersion > 0L) {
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

                        if (!isPlaying && !presetLoading) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(12.dp),
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xB812161A),
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = 10.dp,
                                        vertical = 5.dp
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = HatsunemifyIcons.Pause,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = "Paused",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                    )
                                }
                            }
                        }

                        if (presetLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0x5512161A)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.White.copy(alpha = 0.94f),
                                    shadowElevation = 4.dp,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(
                                            horizontal = 16.dp,
                                            vertical = 10.dp
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.5.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = "Loading preset...",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackCapsuleDock(
    isPlaying: Boolean,
    reversed: Boolean,
    enabled: Boolean,
    onPlayPause: () -> Unit,
    onReplay: () -> Unit,
    onToggleReverse: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onPlayPause,
                enabled = enabled,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = if (isPlaying) HatsunemifyIcons.Pause else HatsunemifyIcons.Play,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isPlaying) "Pause" else "Play")
            }

            FilledTonalButton(
                onClick = onReplay,
                enabled = enabled,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(
                    imageVector = HatsunemifyIcons.Replay,
                    contentDescription = "Replay",
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Replay")
            }

            FilledTonalButton(
                onClick = onToggleReverse,
                enabled = enabled,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = if (reversed) {
                    ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                } else {
                    ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            ) {
                Icon(
                    imageVector = HatsunemifyIcons.Reverse,
                    contentDescription = "Reverse",
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (reversed) "Reverse ON" else "Reverse")
            }
        }
    }
}

@Composable
private fun PresetSidebarCard(
    summary: PresetSummary,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        onClick = { if (!selected) onSelect() },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(34.dp),
                shape = RoundedCornerShape(10.dp),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                border = if (selected) null else BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant
                ),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = summary.name.take(1).uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (summary.isBuiltIn) "Built-in" else "Custom",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            if (!summary.isBuiltIn) {
                IconButton(
                    onClick = onRequestDelete,
                    enabled = enabled,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = HatsunemifyIcons.Delete,
                        contentDescription = "Delete ${summary.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetChipCard(
    summary: PresetSummary,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    Surface(
        onClick = { if (!selected) onSelect() },
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(
                start = 12.dp,
                end = if (!summary.isBuiltIn && selected) 4.dp else 12.dp,
                top = 8.dp,
                bottom = 8.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = summary.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            if (!summary.isBuiltIn && selected) {
                IconButton(
                    onClick = onRequestDelete,
                    enabled = enabled,
                    modifier = Modifier.size(24.dp),
                ) {
                    Icon(
                        imageVector = HatsunemifyIcons.Delete,
                        contentDescription = "Delete ${summary.name}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorBannerCard(
    message: String,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = HatsunemifyIcons.Close,
                    contentDescription = "Dismiss",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private fun PresetSummary.cacheKey(): String =
    if (isBuiltIn) "builtin:$id" else "custom:$id"

private fun formatTenths(value: Double): String {
    val scaled = (value * 10.0).roundToInt()
    val whole = scaled / 10
    val frac = abs(scaled % 10)
    return "$whole.$frac"
}