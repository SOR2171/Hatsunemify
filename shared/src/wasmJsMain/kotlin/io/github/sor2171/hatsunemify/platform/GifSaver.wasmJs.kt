package io.github.sor2171.hatsunemify.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(len) => new Uint8Array(len)")
private external fun createGifUint8Array(len: Int): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(view, index, value) => { view[index] = value; }")
private external fun setGifUint8Byte(view: JsAny, index: Int, value: Int)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """(fileName, bytesView) => {
  const blob = new Blob([bytesView], { type: 'image/gif' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = fileName;
  a.style.display = 'none';
  document.body.appendChild(a);
  a.click();
  setTimeout(() => {
    if (a.parentNode) a.parentNode.removeChild(a);
    URL.revokeObjectURL(url);
  }, 1000);
}"""
)
private external fun triggerBrowserGifDownload(fileName: String, bytesView: JsAny)

@OptIn(ExperimentalWasmJsInterop::class)
@Composable
actual fun rememberGifSaver(
    onSaved: (String) -> Unit,
    onError: (String) -> Unit,
): GifSaver {
    val currentOnSaved by rememberUpdatedState(onSaved)
    val currentOnError by rememberUpdatedState(onError)

    return remember {
        object : GifSaver {
            override fun save(suggestedFileName: String, gifBytes: ByteArray) {
                try {
                    val view = createGifUint8Array(gifBytes.size)
                    for (i in gifBytes.indices) {
                        setGifUint8Byte(view, i, gifBytes[i].toInt() and 0xFF)
                    }
                    triggerBrowserGifDownload(suggestedFileName, view)
                    currentOnSaved(suggestedFileName)
                } catch (t: Throwable) {
                    currentOnError(t.message ?: t::class.simpleName ?: "Failed to download GIF")
                }
            }
        }
    }
}
