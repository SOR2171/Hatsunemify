package io.github.sor2171.hatsunemify.model

data class ResolvedImages(
    val source: RgbImage,
    val target: RgbImage,
    val weights: IntArray,
)
