package io.github.sor2171.hatsunemify.worker

import io.github.sor2171.hatsunemify.algo.ProgressMessage
import io.github.sor2171.hatsunemify.algo.ProgressSink
import io.github.sor2171.hatsunemify.algo.processMorph
import io.github.sor2171.hatsunemify.model.Algorithm
import io.github.sor2171.hatsunemify.model.GenerationSettings
import io.github.sor2171.hatsunemify.model.ResolvedImages
import io.github.sor2171.hatsunemify.model.RgbImage

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(handler) => { self.onmessage = (event) => { handler(event.data); }; }")
private external fun registerMessageHandler(handler: (JsAny) -> Unit)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("() => { self.postMessage({ type: 'ready' }); }")
private external fun postReady()

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(text) => { self.postMessage(text); }")
private external fun postText(text: String)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => typeof data === 'string'")
private external fun isStringData(data: JsAny): Boolean

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => String(data)")
private external fun asString(data: JsAny): String

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => String(data && data.type ? data.type : '')")
private external fun getMessageType(data: JsAny): String

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => String(data.name || 'Custom Morph')")
private external fun getStartName(data: JsAny): String

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data.sidelen | 0")
private external fun getStartSidelen(data: JsAny): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data.proximityImportance | 0")
private external fun getStartProximity(data: JsAny): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => String(data.algorithm || 'GENETIC')")
private external fun getStartAlgorithm(data: JsAny): String

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data.sourceRgb")
private external fun getStartSourceBuffer(data: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data.targetRgb")
private external fun getStartTargetBuffer(data: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data.weights")
private external fun getStartWeightsBuffer(data: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(buf) => new Uint8Array(buf)")
private external fun wrapUint8Array(buf: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(len) => new Uint8Array(len)")
private external fun createUint8Array(len: Int): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view) => view.length | 0")
private external fun uint8Length(view: JsAny): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view, i) => view[i] | 0")
private external fun uint8Get(view: JsAny, index: Int): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view, i, v) => { view[i] = v; }")
private external fun uint8Set(view: JsAny, index: Int, value: Int)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(len) => new Int32Array(len)")
private external fun createInt32Array(len: Int): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view, i, v) => { view[i] = v; }")
private external fun int32Set(view: JsAny, index: Int, value: Int)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(fraction) => { self.postMessage({ type: 'progress', fraction: fraction }); }")
private external fun postProgress(fraction: Float)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(width, height, rgbView) => { const buf = rgbView.buffer; self.postMessage({ type: 'preview', width: width, height: height, rgb: buf }, [buf]); }")
private external fun postPreview(width: Int, height: Int, rgbView: JsAny)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(name, width, height, sourceView, assignView) => { const sBuf = sourceView.buffer; const aBuf = assignView.buffer; self.postMessage({ type: 'done', name: name, width: width, height: height, sourceRgb: sBuf, assignments: aBuf }, [sBuf, aBuf]); }")
private external fun postDone(
    name: String,
    width: Int,
    height: Int,
    sourceView: JsAny,
    assignView: JsAny,
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(message) => { self.postMessage({ type: 'error', message: message }); }")
private external fun postError(message: String)

fun handleWorkerMessage(message: String): String {
    val defaultAlgo = Algorithm.GENETIC
    val probe = RgbImage(1, 1, byteArrayOf(0, 0, 0))
    return if (message == "ping") {
        "pong:core-ready:${defaultAlgo.name}:${probe.width}x${probe.height}"
    } else {
        "echo:$message"
    }
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun JsAny.bufferToKotlinByteArray(): ByteArray {
    val view = wrapUint8Array(this)
    val len = uint8Length(view)
    val out = ByteArray(len)
    for (i in 0 until len) {
        out[i] = uint8Get(view, i).toByte()
    }
    return out
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun ByteArray.toJsUint8Array(): JsAny {
    val view = createUint8Array(size)
    for (i in indices) {
        uint8Set(view, i, this[i].toInt() and 0xFF)
    }
    return view
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun IntArray.toJsInt32Array(): JsAny {
    val view = createInt32Array(size)
    for (i in indices) {
        int32Set(view, i, this[i])
    }
    return view
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun handleStartCommand(data: JsAny) {
    val name = getStartName(data)
    val sidelen = getStartSidelen(data)
    val proximityImportance = getStartProximity(data).toLong()
    val algorithm = if (getStartAlgorithm(data) == Algorithm.OPTIMAL.name) {
        Algorithm.OPTIMAL
    } else {
        Algorithm.GENETIC
    }
    val sourceBytes = getStartSourceBuffer(data).bufferToKotlinByteArray()
    val targetBytes = getStartTargetBuffer(data).bufferToKotlinByteArray()
    val weightBytes = getStartWeightsBuffer(data).bufferToKotlinByteArray()
    val weights = IntArray(weightBytes.size) { i -> weightBytes[i].toInt() and 0xFF }

    val resolved = ResolvedImages(
        source = RgbImage(sidelen, sidelen, sourceBytes),
        target = RgbImage(sidelen, sidelen, targetBytes),
        weights = weights,
    )
    val settings = GenerationSettings(
        id = "worker-job",
        name = name,
        proximityImportance = proximityImportance,
        algorithm = algorithm,
        sidelen = sidelen,
    )

    val preset = processMorph(
        resolved = resolved,
        settings = settings,
        sink = ProgressSink { msg ->
            when (msg) {
                is ProgressMessage.Progress -> postProgress(msg.fraction)
                is ProgressMessage.Preview -> postPreview(
                    width = msg.width,
                    height = msg.height,
                    rgbView = msg.rgb.toJsUint8Array(),
                )
                is ProgressMessage.Done -> Unit
                ProgressMessage.Cancelled -> Unit
            }
        },
        isCancelled = { false },
    )

    if (preset != null) {
        postDone(
            name = preset.inner.name,
            width = preset.inner.width,
            height = preset.inner.height,
            sourceView = preset.inner.sourceImg.toJsUint8Array(),
            assignView = preset.assignments.toJsInt32Array(),
        )
    } else {
        postError("Morph generation was cancelled.")
    }
}

@OptIn(ExperimentalWasmJsInterop::class)
fun main() {
    registerMessageHandler { data ->
        if (isStringData(data)) {
            postText(handleWorkerMessage(asString(data)))
        } else {
            try {
                when (getMessageType(data)) {
                    "start" -> handleStartCommand(data)
                    else -> postError("Unknown worker message type: ${getMessageType(data)}")
                }
            } catch (t: Throwable) {
                postError(t.message ?: t::class.simpleName ?: "Unknown worker error")
            }
        }
    }
    postReady()
}
