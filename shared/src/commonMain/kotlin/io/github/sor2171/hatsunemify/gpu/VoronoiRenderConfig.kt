package io.github.sor2171.hatsunemify.gpu

data class VoronoiRenderConfig(
    val width: Int = 512,
    val height: Int = 512,
    val stagingBufferCount: Int = 2,
) {
    init {
        require(width > 0 && height > 0) {
            "Render dimensions must be positive: ${width}x$height"
        }
        require(width % 64 == 0) {
            "Render width must be a multiple of 64 for 256-byte row alignment: $width"
        }
        require(stagingBufferCount in 2..3) {
            "Staging buffer count must be 2 or 3, got $stagingBufferCount"
        }
    }

    val bytesPerRow: Int
        get() = width * 4

    val totalBytes: Int
        get() = width * height * 4
}
