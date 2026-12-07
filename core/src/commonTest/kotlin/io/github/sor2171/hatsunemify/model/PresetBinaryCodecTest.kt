package io.github.sor2171.hatsunemify.model

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PresetBinaryCodecTest {

    @Test
    fun roundTripAsciiAndUnicodePreset() {
        val rgb = byteArrayOf(
            10, 20, 30,
            40, 50, 60,
            70, 80, 90,
            100, 110, 120,
        )
        val assignments = intArrayOf(3, 1, 0, 2)
        val saved = SavedPreset(
            id = "custom-id-01",
            preset = Preset(
                inner = UnprocessedPreset(
                    name = "初音ミク / 测试Morph",
                    width = 2,
                    height = 2,
                    sourceImg = rgb,
                ),
                assignments = assignments,
            ),
        )

        val encoded = PresetBinaryCodec.encode(saved)
        val header = PresetBinaryCodec.decodeHeader(encoded)
        val decoded = PresetBinaryCodec.decode(encoded)

        assertEquals(saved.id, header.id)
        assertEquals(saved.preset.inner.name, header.name)
        assertEquals(2, header.width)
        assertEquals(2, header.height)

        assertEquals(saved.id, decoded.id)
        assertEquals(saved.preset.inner.name, decoded.preset.inner.name)
        assertEquals(2, decoded.preset.inner.width)
        assertEquals(2, decoded.preset.inner.height)
        assertContentEquals(rgb, decoded.preset.inner.sourceImg)
        assertContentEquals(assignments, decoded.preset.assignments)
    }

    @Test
    fun rejectsCorruptAndOutOfRangePayloads() {
        val valid = PresetBinaryCodec.encode(
            SavedPreset(
                id = "id1",
                preset = Preset(
                    inner = UnprocessedPreset("test", 2, 2, ByteArray(12) { it.toByte() }),
                    assignments = intArrayOf(0, 1, 2, 3),
                ),
            ),
        )

        // Invalid magic
        val badMagic = valid.copyOf()
        badMagic[0] = 'X'.code.toByte()
        assertFailsWith<IllegalArgumentException> { PresetBinaryCodec.decodeHeader(badMagic) }
        assertFailsWith<IllegalArgumentException> { PresetBinaryCodec.decode(badMagic) }

        // Unsupported version
        val badVersion = valid.copyOf()
        badVersion[4] = 99
        assertFailsWith<IllegalArgumentException> { PresetBinaryCodec.decodeHeader(badVersion) }

        // Truncated payload
        val truncated = valid.copyOf(valid.size - 1)
        assertFailsWith<IllegalArgumentException> { PresetBinaryCodec.decode(truncated) }

        // Out-of-range assignment index (last int in payload)
        val badAssign = valid.copyOf()
        badAssign[badAssign.size - 4] = 99
        assertFailsWith<IllegalArgumentException> { PresetBinaryCodec.decode(badAssign) }
    }

    @Test
    fun downscaleToMaxDimensionPreservesAspectRatioAndBlendsOverlay() {
        // 8x4 gradient-like image -> maxDimension 4 -> 4x2
        val src = RgbImage(
            width = 8,
            height = 4,
            rgb = ByteArray(8 * 4 * 3) { 100.toByte() },
        )
        val noOp = src.downscaleToMaxDimension(8)
        assertEquals(8, noOp.width)
        assertEquals(4, noOp.height)

        val scaled = src.downscaleToMaxDimension(4)
        assertEquals(4, scaled.width)
        assertEquals(2, scaled.height)
        assertEquals(100, scaled.rgb[0].toInt() and 0xFF)

        val a = RgbImage(2, 2, ByteArray(12) { 0 })
        val b = RgbImage(2, 2, ByteArray(12) { 200.toByte() })
        val blended = blendRgbOverlay(a, b, 0.25f)
        assertEquals(50, blended.rgb[0].toInt() and 0xFF)
    }
}
