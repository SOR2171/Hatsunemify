package io.github.sor2171.hatsunemify.platform

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberGifSaver(
    onSaved: (String) -> Unit,
    onError: (String) -> Unit,
): GifSaver {
    if (LocalInspectionMode.current) {
        return remember {
            object : GifSaver {
                override fun save(suggestedFileName: String, gifBytes: ByteArray) = Unit
            }
        }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnSaved by rememberUpdatedState(onSaved)
    val currentOnError by rememberUpdatedState(onError)
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/gif"),
    ) { uri: Uri? ->
        val bytes = pendingBytes
        pendingBytes = null
        if (uri == null || bytes == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(bytes)
                } ?: throw IllegalStateException("Could not open destination URI for writing")
                withContext(Dispatchers.Main) {
                    currentOnSaved(uri.lastPathSegment ?: "GIF saved")
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    currentOnError(t.message ?: t::class.simpleName ?: "Failed to save GIF")
                }
            }
        }
    }

    return remember(launcher) {
        object : GifSaver {
            override fun save(suggestedFileName: String, gifBytes: ByteArray) {
                pendingBytes = gifBytes
                launcher.launch(suggestedFileName)
            }
        }
    }
}
