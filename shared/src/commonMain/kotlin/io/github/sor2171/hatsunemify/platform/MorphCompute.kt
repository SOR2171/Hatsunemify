package io.github.sor2171.hatsunemify.platform

import io.github.sor2171.hatsunemify.algo.ProgressMessage
import io.github.sor2171.hatsunemify.model.GenerationSettings
import io.github.sor2171.hatsunemify.model.ResolvedImages
import kotlinx.coroutines.flow.Flow

expect fun computeMorphFlow(
    resolved: ResolvedImages,
    settings: GenerationSettings,
): Flow<ProgressMessage>
