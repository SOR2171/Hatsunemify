package io.github.sor2171.hatsunemify.gpu

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.nio.ByteBuffer

actual class MutableRgbaImageBitmap actual constructor(
    actual val width: Int,
    actual val height: Int,
) : AutoCloseable {
    private val expectedByteCount: Int = width * height * 4
    private val androidBitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    actual val imageBitmap: ImageBitmap = androidBitmap.asImageBitmap()

    private var cachedArrayRef: ByteArray? = null
    private var cachedByteBuffer: ByteBuffer? = null

    init {
        require(width > 0 && height > 0) { "Bitmap dimensions must be positive: ${width}x$height" }
    }

    actual fun updateFromRgba(rgbaBytes: ByteArray) {
        require(rgbaBytes.size == expectedByteCount) {
            "Expected $expectedByteCount RGBA bytes, got ${rgbaBytes.size}"
        }
        val buffer = if (cachedArrayRef === rgbaBytes && cachedByteBuffer != null) {
            cachedByteBuffer!!.apply { rewind() }
        } else {
            ByteBuffer.wrap(rgbaBytes).also {
                cachedArrayRef = rgbaBytes
                cachedByteBuffer = it
            }
        }
        androidBitmap.copyPixelsFromBuffer(buffer)
    }

    actual override fun close() {
        cachedByteBuffer = null
        cachedArrayRef = null
        if (!androidBitmap.isRecycled) {
            androidBitmap.recycle()
        }
    }
}
