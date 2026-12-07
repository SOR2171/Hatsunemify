package io.github.sor2171.hatsunemify.platform

import io.github.sor2171.hatsunemify.model.RgbImage
import io.github.sor2171.hatsunemify.model.downscaleToMaxDimension
import io.github.sor2171.hatsunemify.resources.decodePngToRgb

actual fun decodeAndScaleImage(bytes: ByteArray, maxDimension: Int): RgbImage =
    decodePngToRgb(bytes).downscaleToMaxDimension(maxDimension)
