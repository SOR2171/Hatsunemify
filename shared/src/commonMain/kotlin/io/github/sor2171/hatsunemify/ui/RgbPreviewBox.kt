package io.github.sor2171.hatsunemify.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.sor2171.hatsunemify.gpu.MutableRgbaImageBitmap
import io.github.sor2171.hatsunemify.model.RgbImage

@Composable
fun RgbImagePreview(
    image: RgbImage?,
    modifier: Modifier = Modifier,
    placeholder: String = "No image",
    filterQuality: FilterQuality = FilterQuality.Low,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF141418)),
        contentAlignment = Alignment.Center,
    ) {
        if (image == null) {
            Text(
                text = placeholder,
                color = Color.LightGray,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(8.dp),
            )
        } else {
            val bitmap = remember(image.width, image.height) {
                MutableRgbaImageBitmap(image.width, image.height)
            }
            val rgbaBuffer = remember(image.width, image.height) {
                ByteArray(image.width * image.height * 4)
            }
            DisposableEffect(bitmap) {
                onDispose { bitmap.close() }
            }
            val renderedImage = remember(image) {
                val pixelCount = image.width * image.height
                val src = image.rgb
                var srcIdx = 0
                var dstIdx = 0
                for (i in 0 until pixelCount) {
                    rgbaBuffer[dstIdx++] = src[srcIdx++]
                    rgbaBuffer[dstIdx++] = src[srcIdx++]
                    rgbaBuffer[dstIdx++] = src[srcIdx++]
                    rgbaBuffer[dstIdx++] = 0xFF.toByte()
                }
                bitmap.updateFromRgba(rgbaBuffer)
                image
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Reference renderedImage so Canvas invalidates whenever a new image arrives.
                if (renderedImage.width > 0) {
                    drawImage(
                        image = bitmap.imageBitmap,
                        dstSize = IntSize(
                            width = size.width.toInt().coerceAtLeast(1),
                            height = size.height.toInt().coerceAtLeast(1),
                        ),
                        filterQuality = filterQuality,
                    )
                }
            }
        }
    }
}
