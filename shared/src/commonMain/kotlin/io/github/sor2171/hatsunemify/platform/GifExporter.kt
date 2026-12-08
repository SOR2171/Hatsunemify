package io.github.sor2171.hatsunemify.platform

import io.github.sor2171.hatsunemify.gif.GifEncoder
import io.github.sor2171.hatsunemify.gif.MedianCutPalette
import io.github.sor2171.hatsunemify.gpu.VoronoiRenderer
import io.github.sor2171.hatsunemify.model.Preset
import io.github.sor2171.hatsunemify.sim.MorphSim
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

data class GifExportConfig(
    val width: Int = 384,
    val height: Int = 384,
    val totalFrames: Int = 100,
    val stepsPerFrame: Int = 7,
    val frameDelayCs: Int = 8,
    val startHoldCs: Int = 40,
    val endHoldCs: Int = 120,
    val maxBytes: Int = 10 * 1024 * 1024,
    val loopCount: Int = -1,
) {
    init {
        require(width > 0 && height > 0) {
            "GIF export dimensions must be positive: ${width}x$height"
        }
        require(width % 64 == 0) {
            "GIF export width must be a multiple of 64: $width"
        }
        require(totalFrames > 0) { "totalFrames must be positive: $totalFrames" }
        require(stepsPerFrame > 0) { "stepsPerFrame must be positive: $stepsPerFrame" }
    }
}

fun buildGifFileName(presetName: String, reversed: Boolean): String {
    val prefix = if (reversed) "unhatsunemify_" else "hatsunemify_"
    val sanitized = presetName
        .trim()
        .map { ch -> if (ch.isLetterOrDigit() || ch == '_' || ch == '-') ch else '_' }
        .joinToString("")
        .trim('_')
        .ifEmpty { "morph" }
    return "$prefix$sanitized.gif"
}

suspend fun exportMorphGif(
    preset: Preset,
    reversed: Boolean,
    renderer: VoronoiRenderer,
    gpuDispatcher: CoroutineDispatcher,
    config: GifExportConfig = GifExportConfig(),
    onProgress: (currentFrame: Int, totalFrames: Int) -> Unit = { _, _ -> },
): ByteArray {
    val exportSim = MorphSim.fromPreset(preset).apply {
        preparePlay(reverse = reversed)
    }

    val palette = withContext(Dispatchers.Default) {
        MedianCutPalette.fromRgbaFloats(exportSim.colors, exportSim.cellCount)
    }

    val encoder = GifEncoder(
        width = config.width,
        height = config.height,
        paletteRgb = palette.paletteRgb,
        loopCount = config.loopCount,
    )
    val frameRgba = ByteArray(renderer.totalBytes)
    val indexed = ByteArray(config.width * config.height)

    for (frame in 0 until config.totalFrames) {
        currentCoroutineContext().ensureActive()

        withContext(gpuDispatcher) {
            renderer.renderFrameToRgba(
                positions = exportSim.positions,
                logicalSize = exportSim.logicalSize,
                destination = frameRgba,
            )
        }

        currentCoroutineContext().ensureActive()

        val delayCs = when (frame) {
            0 -> config.startHoldCs
            config.totalFrames - 1 -> config.endHoldCs
            else -> config.frameDelayCs
        }

        withContext(Dispatchers.Default) {
            palette.quantizeRgbaNearest(
                srcRgba = frameRgba,
                srcWidth = renderer.width,
                srcHeight = renderer.height,
                dstWidth = config.width,
                dstHeight = config.height,
                dstIndexed = indexed,
            )
            encoder.addFrame(indexedPixels = indexed, delayCentiseconds = delayCs)
        }

        onProgress(frame + 1, config.totalFrames)

        if (encoder.currentByteSize >= config.maxBytes) {
            break
        }

        if (frame < config.totalFrames - 1) {
            withContext(Dispatchers.Default) {
                repeat(config.stepsPerFrame) {
                    exportSim.update()
                }
            }
        }

        // Yield to event loop so Compose UI progress & cancel button remain responsive (especially on WasmJS).
        delay(1.milliseconds)
    }

    return encoder.finish()
}
