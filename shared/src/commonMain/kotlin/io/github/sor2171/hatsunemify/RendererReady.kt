package io.github.sor2171.hatsunemify

import io.github.sor2171.hatsunemify.gpu.VoronoiRenderer

internal data class RendererReady(
    val renderer: VoronoiRenderer,
) : RendererInitState
