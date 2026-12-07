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

private val SUPPORTED_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")

@Composable
actual fun rememberImagePicker(
    onImagePicked: (PickedImage) -> Unit,
    onError: (String) -> Unit,
): ImagePickerLauncher {
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onImagePicked)
    val currentOnError by rememberUpdatedState(onError)

    return remember(scope) {
        object : ImagePickerLauncher {
            override fun launch() {
                scope.launch(Dispatchers.IO) {
                    try {
                        val dialog = FileDialog(null as Frame?, "Select Image", FileDialog.LOAD)
                        val dir: String?
                        val fileName: String?
                        try {
                            dialog.setFilenameFilter { _, name ->
                                val ext = name.substringAfterLast('.', "").lowercase()
                                ext in SUPPORTED_IMAGE_EXTENSIONS
                            }
                            dialog.isVisible = true
                            dir = dialog.directory
                            fileName = dialog.file
                        } finally {
                            dialog.dispose()
                        }
                        if (dir != null && fileName != null) {
                            val file = File(dir, fileName)
                            val decoded = decodeAndScaleImage(file.readBytes(), maxDimension = 512)
                            withContext(Dispatchers.Main) {
                                currentOnPicked(PickedImage(name = file.name, image = decoded))
                            }
                        }
                    } catch (t: Throwable) {
                        withContext(Dispatchers.Main) {
                            currentOnError(t.message ?: t::class.simpleName ?: "Failed to load image")
                        }
                    }
                }
            }
        }
    }
}
