package io.github.sor2171.hatsunemify.worker

import io.github.sor2171.hatsunemify.model.Algorithm
import io.github.sor2171.hatsunemify.model.RgbImage

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(handler) => { self.onmessage = (event) => { const reply = handler(String(event.data)); self.postMessage(reply); }; }")
private external fun registerMessageHandler(handler: (String) -> String)

fun handleWorkerMessage(message: String): String {
    val defaultAlgo = Algorithm.GENETIC
    val probe = RgbImage(1, 1, byteArrayOf(0, 0, 0))
    return if (message == "ping") {
        "pong:core-ready:${defaultAlgo.name}:${probe.width}x${probe.height}"
    } else {
        "echo:$message"
    }
}

fun main() {
    registerMessageHandler(::handleWorkerMessage)
}
