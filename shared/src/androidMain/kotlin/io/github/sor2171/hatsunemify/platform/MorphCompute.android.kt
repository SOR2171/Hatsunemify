package io.github.sor2171.hatsunemify.platform

import io.github.sor2171.hatsunemify.algo.ProgressMessage
import io.github.sor2171.hatsunemify.algo.ProgressSink
import io.github.sor2171.hatsunemify.algo.processMorph
import io.github.sor2171.hatsunemify.model.GenerationSettings
import io.github.sor2171.hatsunemify.model.ResolvedImages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

actual fun computeMorphFlow(
    resolved: ResolvedImages,
    settings: GenerationSettings,
): Flow<ProgressMessage> = callbackFlow {
    val cancelled = AtomicBoolean(false)
    val job = launch(Dispatchers.Default) {
        try {
            processMorph(
                resolved = resolved,
                settings = settings,
                sink = ProgressSink { msg -> trySend(msg) },
                isCancelled = { cancelled.get() },
            )
            close()
        } catch (ce: CancellationException) {
            cancelled.set(true)
            close()
        } catch (t: Throwable) {
            close(t)
        }
    }
    awaitClose {
        cancelled.set(true)
        job.cancel()
    }
}.buffer(Channel.UNLIMITED)
