package io.github.sor2171.hatsunemify.model

class RgbImage(
    val width: Int,
    val height: Int,
    val rgb: ByteArray,
) {
    init {
        require(width > 0 && height > 0) { "Image dimensions must be positive: ${width}x$height" }
        require(rgb.size == width * height * 3) {
            "Expected ${width * height * 3} RGB bytes, got ${rgb.size}"
        }
    }
}
