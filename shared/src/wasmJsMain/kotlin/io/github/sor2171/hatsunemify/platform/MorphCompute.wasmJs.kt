package io.github.sor2171.hatsunemify.platform

import io.github.sor2171.hatsunemify.algo.ProgressMessage
import io.github.sor2171.hatsunemify.model.GenerationSettings
import io.github.sor2171.hatsunemify.model.Preset
import io.github.sor2171.hatsunemify.model.ResolvedImages
import io.github.sor2171.hatsunemify.model.UnprocessedPreset
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(url) => new Worker(url)")
private external fun createMorphWorker(url: String): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(worker, onMsg, onErr) => { worker.onmessage = (e) => { onMsg(e.data); }; worker.onerror = (e) => { onErr(String(e && e.message ? e.message : 'Worker failed')); }; }")
private external fun attachWorkerListeners(
    worker: JsAny,
    onMessage: (JsAny) -> Unit,
    onError: (String) -> Unit,
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(worker) => { worker.terminate(); }")
private external fun terminateMorphWorker(worker: JsAny)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(worker, name, sidelen, proximity, algo, srcView, tgtView, wView) => { const sBuf = srcView.buffer; const tBuf = tgtView.buffer; const wBuf = wView.buffer; worker.postMessage({ type: 'start', name: name, sidelen: sidelen, proximityImportance: proximity, algorithm: algo, sourceRgb: sBuf, targetRgb: tBuf, weights: wBuf }, [sBuf, tBuf, wBuf]); }")
private external fun postWorkerStart(
    worker: JsAny,
    name: String,
    sidelen: Int,
    proximityImportance: Int,
    algorithm: String,
    sourceView: JsAny,
    targetView: JsAny,
    weightsView: JsAny,
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => String(data && data.type ? data.type : '')")
private external fun getMsgType(data: JsAny): String

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => Number(data.fraction || 0)")
private external fun getMsgFraction(data: JsAny): Float

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data.width | 0")
private external fun getMsgWidth(data: JsAny): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data.height | 0")
private external fun getMsgHeight(data: JsAny): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data.rgb")
private external fun getMsgPreviewRgb(data: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => String(data.name || 'Custom Morph')")
private external fun getMsgDoneName(data: JsAny): String

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data.sourceRgb")
private external fun getMsgDoneSource(data: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data.assignments")
private external fun getMsgDoneAssignments(data: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => String(data.message || 'Worker error')")
private external fun getMsgError(data: JsAny): String

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(len) => new Uint8Array(len)")
private external fun createUint8Array(len: Int): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view, i, v) => { view[i] = v; }")
private external fun uint8Set(view: JsAny, index: Int, value: Int)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(buf) => new Uint8Array(buf)")
private external fun wrapUint8Array(buf: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view) => view.length | 0")
private external fun typedLength(view: JsAny): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view, i) => view[i] | 0")
private external fun uint8Get(view: JsAny, index: Int): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(buf) => new Int32Array(buf)")
private external fun wrapInt32Array(buf: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view, i) => view[i] | 0")
private external fun int32Get(view: JsAny, index: Int): Int

@OptIn(ExperimentalWasmJsInterop::class)
private fun ByteArray.toJsUint8Array(): JsAny {
    val view = createUint8Array(size)
    for (i in indices) {
        uint8Set(view, i, this[i].toInt() and 0xFF)
    }
    return view
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun IntArray.toJsWeightUint8Array(): JsAny {
    val view = createUint8Array(size)
    for (i in indices) {
        uint8Set(view, i, this[i].coerceIn(0, 255))
    }
    return view
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun JsAny.bufferToByteArray(): ByteArray {
    val view = wrapUint8Array(this)
    val len = typedLength(view)
    val out = ByteArray(len)
    for (i in 0 until len) {
        out[i] = uint8Get(view, i).toByte()
    }
    return out
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun JsAny.bufferToIntArray(): IntArray {
    val view = wrapInt32Array(this)
    val len = typedLength(view)
    val out = IntArray(len)
    for (i in 0 until len) {
        out[i] = int32Get(view, i)
    }
    return out
}

@OptIn(ExperimentalWasmJsInterop::class)
actual fun computeMorphFlow(
    resolved: ResolvedImages,
    settings: GenerationSettings,
): Flow<ProgressMessage> = callbackFlow {
    val worker = createMorphWorker("worker/morphWorker.js")
    var started = false

    attachWorkerListeners(
        worker = worker,
        onMessage = { data ->
            when (getMsgType(data)) {
                "ready" -> {
                    if (!started) {
                        started = true
                        postWorkerStart(
                            worker = worker,
                            name = settings.name,
                            sidelen = settings.sidelen,
                            proximityImportance = settings.proximityImportance.toInt(),
                            algorithm = settings.algorithm.name,
                            sourceView = resolved.source.rgb.toJsUint8Array(),
                            targetView = resolved.target.rgb.toJsUint8Array(),
                            weightsView = resolved.weights.toJsWeightUint8Array(),
                        )
                    }
                }
                "progress" -> {
                    trySend(ProgressMessage.Progress(getMsgFraction(data)))
                }
                "preview" -> {
                    val width = getMsgWidth(data)
                    val height = getMsgHeight(data)
                    val rgb = getMsgPreviewRgb(data).bufferToByteArray()
                    trySend(ProgressMessage.Preview(width, height, rgb))
                }
                "done" -> {
                    val preset = Preset(
                        inner = UnprocessedPreset(
                            name = getMsgDoneName(data),
                            width = getMsgWidth(data),
                            height = getMsgHeight(data),
                            sourceImg = getMsgDoneSource(data).bufferToByteArray(),
                        ),
                        assignments = getMsgDoneAssignments(data).bufferToIntArray(),
                    )
                    trySend(ProgressMessage.Done(preset))
                    close()
                }
                "error" -> {
                    close(IllegalStateException(getMsgError(data)))
                }
            }
        },
        onError = { errMsg ->
            close(IllegalStateException(errMsg))
        },
    )

    awaitClose {
        terminateMorphWorker(worker)
    }
}.buffer(Channel.UNLIMITED)
