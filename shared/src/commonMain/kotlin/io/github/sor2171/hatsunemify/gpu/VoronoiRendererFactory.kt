package io.github.sor2171.hatsunemify.gpu

import kotlinx.coroutines.CancellationException

internal expect suspend fun createFallbackVoronoiRenderer(
    config: VoronoiRenderConfig = VoronoiRenderConfig(),
): VoronoiRenderer?

suspend fun createBestVoronoiRenderer(
    config: VoronoiRenderConfig = VoronoiRenderConfig(),
): VoronoiRenderer? {
    val wgpu = try {
        createWgpuVoronoiRenderer(config)
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    }
    if (wgpu != null) {
        return wgpu
    }
    return createFallbackVoronoiRenderer(config)
}
