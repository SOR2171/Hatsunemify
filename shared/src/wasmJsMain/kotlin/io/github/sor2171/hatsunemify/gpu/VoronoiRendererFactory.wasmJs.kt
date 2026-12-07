package io.github.sor2171.hatsunemify.gpu

internal actual suspend fun createFallbackVoronoiRenderer(
    config: VoronoiRenderConfig,
): VoronoiRenderer? = WebGl2VoronoiRenderer.create(config)
