package io.github.sor2171.hatsunemify.platform

import androidx.compose.runtime.Composable
import io.github.sor2171.hatsunemify.model.RgbImage

data class PickedImage(
    val name: String,
    val image: RgbImage,
)

interface ImagePickerLauncher {
    fun launch()
}

@Composable
expect fun rememberImagePicker(
    onImagePicked: (PickedImage) -> Unit,
    onError: (String) -> Unit,
): ImagePickerLauncher
