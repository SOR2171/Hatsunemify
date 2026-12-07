package io.github.sor2171.hatsunemify.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.sor2171.hatsunemify.model.PresetBinaryCodec
import io.github.sor2171.hatsunemify.model.SavedPreset
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(onOpen, onError) => { if (!window.indexedDB) { onError('IndexedDB is unavailable'); return; } const req = window.indexedDB.open('hatsunemify_db', 1); req.onupgradeneeded = () => { const db = req.result; if (!db.objectStoreNames.contains('presets')) { db.createObjectStore('presets', { keyPath: 'id' }); } }; req.onsuccess = () => { onOpen(req.result); }; req.onerror = () => { onError(String(req.error && req.error.message ? req.error.message : 'IndexedDB open failed')); }; }")
private external fun idbOpen(
    onOpen: (JsAny) -> Unit,
    onError: (String) -> Unit,
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(db) => { db.close(); }")
private external fun idbClose(db: JsAny)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(db, onSuccess, onError) => { const tx = db.transaction('presets', 'readonly'); const req = tx.objectStore('presets').getAll(); req.onsuccess = () => { onSuccess(req.result || []); }; req.onerror = () => { onError(String(req.error && req.error.message ? req.error.message : 'IndexedDB getAll failed')); }; }")
private external fun idbGetAll(
    db: JsAny,
    onSuccess: (JsAny) -> Unit,
    onError: (String) -> Unit,
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(db, id, onFound, onNotFound, onError) => { const tx = db.transaction('presets', 'readonly'); const req = tx.objectStore('presets').get(id); req.onsuccess = () => { if (req.result && req.result.data) { onFound(req.result.data); } else { onNotFound(); } }; req.onerror = () => { onError(String(req.error && req.error.message ? req.error.message : 'IndexedDB get failed')); }; }")
private external fun idbGetById(
    db: JsAny,
    id: String,
    onFound: (JsAny) -> Unit,
    onNotFound: () -> Unit,
    onError: (String) -> Unit,
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(db, id, name, dataView, onSuccess, onError) => { const tx = db.transaction('presets', 'readwrite'); let settled = false; const fail = (fallback) => { if (settled) return; settled = true; onError(String(tx.error && tx.error.message ? tx.error.message : fallback)); }; tx.objectStore('presets').put({ id: id, name: name, data: dataView }); tx.oncomplete = () => { if (!settled) { settled = true; onSuccess(); } }; tx.onerror = () => fail('IndexedDB put failed'); tx.onabort = () => fail('IndexedDB put aborted'); }")
private external fun idbPut(
    db: JsAny,
    id: String,
    name: String,
    dataView: JsAny,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(db, id, onSuccess, onError) => { const tx = db.transaction('presets', 'readwrite'); let settled = false; const fail = (fallback) => { if (settled) return; settled = true; onError(String(tx.error && tx.error.message ? tx.error.message : fallback)); }; tx.objectStore('presets').delete(id); tx.oncomplete = () => { if (!settled) { settled = true; onSuccess(); } }; tx.onerror = () => fail('IndexedDB delete failed'); tx.onabort = () => fail('IndexedDB delete aborted'); }")
private external fun idbDelete(
    db: JsAny,
    id: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(arr) => arr.length | 0")
private external fun jsArrayLength(arr: JsAny): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(arr, i) => arr[i]")
private external fun jsArrayGet(arr: JsAny, index: Int): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(record) => record.data")
private external fun recordData(record: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(len) => new Uint8Array(len)")
private external fun createUint8Array(len: Int): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view, i, v) => { view[i] = v; }")
private external fun uint8Set(view: JsAny, index: Int, value: Int)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(data) => data instanceof Uint8Array ? data : new Uint8Array(data)")
private external fun ensureUint8View(data: JsAny): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view) => view.length | 0")
private external fun uint8Length(view: JsAny): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view, i) => view[i] | 0")
private external fun uint8Get(view: JsAny, index: Int): Int

@OptIn(ExperimentalWasmJsInterop::class)
private fun ByteArray.toJsUint8Array(): JsAny {
    val view = createUint8Array(size)
    for (i in indices) {
        uint8Set(view, i, this[i].toInt() and 0xFF)
    }
    return view
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun JsAny.toKotlinByteArray(): ByteArray {
    val view = ensureUint8View(this)
    val len = uint8Length(view)
    return ByteArray(len) { i -> uint8Get(view, i).toByte() }
}

@OptIn(ExperimentalWasmJsInterop::class)
private class IndexedDbPresetStorage : PresetStorage {
    private suspend fun openDatabase(): JsAny = suspendCancellableCoroutine { cont ->
        idbOpen(
            onOpen = { db ->
                if (cont.isActive) {
                    cont.resume(db)
                } else {
                    idbClose(db)
                }
            },
            onError = { msg ->
                if (cont.isActive) {
                    cont.resumeWithException(IllegalStateException(msg))
                }
            },
        )
    }

    private suspend inline fun <T> withDatabase(crossinline block: (JsAny, (T) -> Unit, (String) -> Unit) -> Unit): T {
        val db = openDatabase()
        try {
            return suspendCancellableCoroutine { cont ->
                block(
                    db,
                    { value -> if (cont.isActive) cont.resume(value) },
                    { err -> if (cont.isActive) cont.resumeWithException(IllegalStateException(err)) },
                )
            }
        } finally {
            idbClose(db)
        }
    }

    override suspend fun listCustomPresets(): List<PresetSummary> = withDatabase { db, onOk, onErr ->
        idbGetAll(
            db = db,
            onSuccess = { arr ->
                val count = jsArrayLength(arr)
                val out = ArrayList<PresetSummary>(count)
                for (i in 0 until count) {
                    val rec = jsArrayGet(arr, i)
                    runCatching {
                        val bytes = recordData(rec).toKotlinByteArray()
                        val header = PresetBinaryCodec.decodeHeader(bytes)
                        out.add(PresetSummary(id = header.id, name = header.name, isBuiltIn = false))
                    }
                }
                onOk(out)
            },
            onError = onErr,
        )
    }

    override suspend fun loadCustomPreset(id: String): SavedPreset? = withDatabase { db, onOk, onErr ->
        idbGetById(
            db = db,
            id = id,
            onFound = { raw ->
                val decoded = runCatching {
                    PresetBinaryCodec.decode(raw.toKotlinByteArray())
                }.getOrNull()
                onOk(decoded)
            },
            onNotFound = { onOk(null) },
            onError = onErr,
        )
    }

    override suspend fun saveCustomPreset(saved: SavedPreset) {
        val bytes = PresetBinaryCodec.encode(saved).toJsUint8Array()
        withDatabase<Unit> { db, onOk, onErr ->
            idbPut(
                db = db,
                id = saved.id,
                name = saved.preset.inner.name,
                dataView = bytes,
                onSuccess = { onOk(Unit) },
                onError = onErr,
            )
        }
    }

    override suspend fun deleteCustomPreset(id: String) {
        withDatabase<Unit> { db, onOk, onErr ->
            idbDelete(
                db = db,
                id = id,
                onSuccess = { onOk(Unit) },
                onError = onErr,
            )
        }
    }
}

@Composable
actual fun rememberPresetStorage(): PresetStorage = remember { IndexedDbPresetStorage() }
