package io.github.sor2171.hatsunemify.model

class WeightMap(
    val width: Int,
    val height: Int,
    val weights: ByteArray,
) {
    init {
        require(width > 0 && height > 0) { "WeightMap dimensions must be positive: ${width}x$height" }
        require(weights.size == width * height) {
            "Expected ${width * height} weight bytes, got ${weights.size}"
        }
    }

    companion object {
        fun fromRedChannel(image: RgbImage): WeightMap {
            val pixelCount = image.width * image.height
            val weights = ByteArray(pixelCount) { i -> image.rgb[i * 3] }
            return WeightMap(image.width, image.height, weights)
        }
    }
}
