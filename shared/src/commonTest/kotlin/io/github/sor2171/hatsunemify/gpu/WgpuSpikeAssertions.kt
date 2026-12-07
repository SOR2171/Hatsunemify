package io.github.sor2171.hatsunemify.gpu

import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal fun assertMikuClearPixels(bytes: ByteArray) {
    assertEquals(WgpuOffscreenSpike.TOTAL_BYTES, bytes.size, "Expected ${WgpuOffscreenSpike.TOTAL_BYTES} RGBA bytes")
    assertPixelNear(bytes, x = 0, y = 0)
    assertPixelNear(bytes, x = WgpuOffscreenSpike.SIZE - 1, y = WgpuOffscreenSpike.SIZE - 1)
}

private fun assertPixelNear(bytes: ByteArray, x: Int, y: Int) {
    val offset = (y * WgpuOffscreenSpike.SIZE + x) * 4
    val r = bytes[offset].toInt() and 0xFF
    val g = bytes[offset + 1].toInt() and 0xFF
    val b = bytes[offset + 2].toInt() and 0xFF
    val a = bytes[offset + 3].toInt() and 0xFF
    assertTrue(abs(r - 57) <= 2, "Pixel ($x,$y) R=$r expected ~57")
    assertTrue(abs(g - 197) <= 2, "Pixel ($x,$y) G=$g expected ~197")
    assertTrue(abs(b - 187) <= 2, "Pixel ($x,$y) B=$b expected ~187")
    assertTrue(abs(a - 255) <= 2, "Pixel ($x,$y) A=$a expected ~255")
}
