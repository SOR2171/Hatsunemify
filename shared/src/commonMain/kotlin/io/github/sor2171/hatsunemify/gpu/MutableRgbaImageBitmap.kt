package io.github.sor2171.hatsunemify.gpu

import androidx.compose.ui.graphics.ImageBitmap

expect class MutableRgbaImageBitmap(width: Int, height: Int) : AutoCloseable {
    val width: Int
    val height: Int
    val imageBitmap: ImageBitmap

    fun updateFromRgba(rgbaBytes: ByteArray)

    override fun close()
}
