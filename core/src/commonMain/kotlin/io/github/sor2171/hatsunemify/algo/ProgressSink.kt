package io.github.sor2171.hatsunemify.algo

fun interface ProgressSink {
    fun onMessage(message: ProgressMessage)
}
