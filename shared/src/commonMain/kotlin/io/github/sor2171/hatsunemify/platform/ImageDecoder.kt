package io.github.sor2171.hatsunemify.platform

import io.github.sor2171.hatsunemify.model.RgbImage

expect fun decodeAndScaleImage(bytes: ByteArray, maxDimension: Int = 512): RgbImage
