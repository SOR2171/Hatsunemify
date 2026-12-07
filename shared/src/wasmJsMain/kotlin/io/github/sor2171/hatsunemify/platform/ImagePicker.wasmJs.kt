package io.github.sor2171.hatsunemify.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(onLoaded, onFailed) => { const input = document.createElement('input'); input.type = 'file'; input.accept = 'image/*'; input.style.display = 'none'; const cleanup = () => { if (input.parentNode) input.parentNode.removeChild(input); }; input.onchange = () => { const file = input.files && input.files[0]; if (!file) { cleanup(); return; } file.arrayBuffer().then((buf) => { onLoaded(String(file.name || 'image'), new Uint8Array(buf)); cleanup(); }).catch((err) => { onFailed(String(err && err.message ? err.message : 'Failed to read file')); cleanup(); }); }; input.oncancel = cleanup; document.body.appendChild(input); input.click(); }")
private external fun launchBrowserFilePicker(
    onLoaded: (String, JsAny) -> Unit,
    onFailed: (String) -> Unit,
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view) => view.length | 0")
private external fun uint8Length(view: JsAny): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view, i) => view[i] | 0")
private external fun uint8Get(view: JsAny, index: Int): Int

@OptIn(ExperimentalWasmJsInterop::class)
@Composable
actual fun rememberImagePicker(
    onImagePicked: (PickedImage) -> Unit,
    onError: (String) -> Unit,
): ImagePickerLauncher {
    val currentOnPicked by rememberUpdatedState(onImagePicked)
    val currentOnError by rememberUpdatedState(onError)

    return remember {
        object : ImagePickerLauncher {
            override fun launch() {
                launchBrowserFilePicker(
                    onLoaded = { fileName, view ->
                        try {
                            val len = uint8Length(view)
                            val bytes = ByteArray(len) { i -> uint8Get(view, i).toByte() }
                            val decoded = decodeAndScaleImage(bytes, maxDimension = 512)
                            currentOnPicked(PickedImage(name = fileName, image = decoded))
                        } catch (t: Throwable) {
                            currentOnError(t.message ?: t::class.simpleName ?: "Failed to decode image")
                        }
                    },
                    onFailed = { message ->
                        currentOnError(message)
                    },
                )
            }
        }
    }
}
