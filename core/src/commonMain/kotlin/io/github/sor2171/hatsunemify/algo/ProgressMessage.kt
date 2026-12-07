package io.github.sor2171.hatsunemify.algo

import io.github.sor2171.hatsunemify.model.Preset

sealed interface ProgressMessage {
    data class Progress(val fraction: Float) : ProgressMessage
    class Preview(val width: Int, val height: Int, val rgb: ByteArray) : ProgressMessage
    data class Done(val preset: Preset) : ProgressMessage
    data object Cancelled : ProgressMessage
}
