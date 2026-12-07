package io.github.sor2171.hatsunemify.gpu

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

actual class MutableRgbaImageBitmap actual constructor(
    actual val width: Int,
    actual val height: Int,
) : AutoCloseable {
    private val expectedByteCount: Int = width * height * 4
    private val rowBytes: Int = width * 4
    private val imageInfo: ImageInfo = ImageInfo(
        width = width,
        height = height,
        colorType = ColorType.RGBA_8888,
        alphaType = ColorAlphaType.UNPREMUL,
    )
    private val skiaBitmap: Bitmap = Bitmap().apply {
        allocPixels(imageInfo)
    }

    actual val imageBitmap: ImageBitmap = skiaBitmap.asComposeImageBitmap()

    init {
        require(width > 0 && height > 0) { "Bitmap dimensions must be positive: ${width}x$height" }
    }

    actual fun updateFromRgba(rgbaBytes: ByteArray) {
        require(rgbaBytes.size == expectedByteCount) {
            "Expected $expectedByteCount RGBA bytes, got ${rgbaBytes.size}"
        }
        skiaBitmap.installPixels(imageInfo, rgbaBytes, rowBytes)
        skiaBitmap.notifyPixelsChanged()
    }

    actual override fun close() {
        skiaBitmap.close()
    }
}
