package io.github.sor2171.hatsunemify.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
actual fun rememberGifSaver(
    onSaved: (String) -> Unit,
    onError: (String) -> Unit,
): GifSaver {
    val scope = rememberCoroutineScope()
    val currentOnSaved by rememberUpdatedState(onSaved)
    val currentOnError by rememberUpdatedState(onError)

    return remember(scope) {
        object : GifSaver {
            override fun save(suggestedFileName: String, gifBytes: ByteArray) {
                scope.launch(Dispatchers.IO) {
                    try {
                        val dialog = FileDialog(null as Frame?, "Save GIF", FileDialog.SAVE)
                        val dir: String?
                        val fileName: String?
                        try {
                            dialog.file = suggestedFileName
                            dialog.setFilenameFilter { _, name ->
                                name.lowercase().endsWith(".gif")
                            }
                            dialog.isVisible = true
                            dir = dialog.directory
                            fileName = dialog.file
                        } finally {
                            dialog.dispose()
                        }
                        if (dir != null && fileName != null) {
                            val normalizedName = if (fileName.lowercase().endsWith(".gif")) {
                                fileName
                            } else {
                                "$fileName.gif"
                            }
                            val file = File(dir, normalizedName)
                            file.writeBytes(gifBytes)
                            withContext(Dispatchers.Main) {
                                currentOnSaved(file.absolutePath)
                            }
                        }
                    } catch (t: Throwable) {
                        withContext(Dispatchers.Main) {
                            currentOnError(t.message ?: t::class.simpleName ?: "Failed to save GIF")
                        }
                    }
                }
            }
        }
    }
}
