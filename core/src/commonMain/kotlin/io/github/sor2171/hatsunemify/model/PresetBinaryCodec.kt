package io.github.sor2171.hatsunemify.model

/**
 * Little-endian binary codec for persisting [SavedPreset] instances across native and Web IndexedDB.
 */
object PresetBinaryCodec {
    private val MAGIC = byteArrayOf(
        'H'.code.toByte(),
        'T'.code.toByte(),
        'S'.code.toByte(),
        'M'.code.toByte(),
    )
    private const val VERSION: Int = 1

    fun encode(saved: SavedPreset): ByteArray {
        val preset = saved.preset
        val inner = preset.inner
        val width = inner.width
        val height = inner.height
        require(width > 0 && height > 0) { "Preset dimensions must be positive: ${width}x$height" }
        val pixelCountLong = width.toLong() * height.toLong()
        require(pixelCountLong <= Int.MAX_VALUE / 4L) { "Preset dimensions too large: ${width}x$height" }
        val pixelCount = pixelCountLong.toInt()
        require(inner.sourceImg.size == pixelCount * 3) {
            "Expected ${pixelCount * 3} RGB bytes, got ${inner.sourceImg.size}"
        }
        require(preset.assignments.size == pixelCount) {
            "Expected $pixelCount assignments, got ${preset.assignments.size}"
        }

        val idBytes = saved.id.encodeToByteArray()
        val nameBytes = inner.name.encodeToByteArray()
        val totalSize = 4 + 4 + 4 + idBytes.size + 4 + nameBytes.size + 4 + 4 +
            inner.sourceImg.size + pixelCount * 4
        val out = ByteArray(totalSize)
        var offset = 0

        MAGIC.copyInto(out, offset)
        offset += 4
        offset = writeIntLe(out, offset, VERSION)
        offset = writeIntLe(out, offset, idBytes.size)
        idBytes.copyInto(out, offset)
        offset += idBytes.size
        offset = writeIntLe(out, offset, nameBytes.size)
        nameBytes.copyInto(out, offset)
        offset += nameBytes.size
        offset = writeIntLe(out, offset, width)
        offset = writeIntLe(out, offset, height)
        inner.sourceImg.copyInto(out, offset)
        offset += inner.sourceImg.size
        for (i in 0 until pixelCount) {
            offset = writeIntLe(out, offset, preset.assignments[i])
        }
        return out
    }

    fun decodeHeader(bytes: ByteArray): PresetHeader = parseHeader(bytes).header

    fun decode(bytes: ByteArray): SavedPreset {
        val parsed = parseHeader(bytes)
        val header = parsed.header
        val pixelCountLong = header.width.toLong() * header.height.toLong()
        require(pixelCountLong <= Int.MAX_VALUE / 4L) {
            "Preset dimensions too large: ${header.width}x${header.height}"
        }
        val pixelCount = pixelCountLong.toInt()
        val sourceByteCount = pixelCount * 3
        val assignmentsByteCount = pixelCount * 4
        val expectedTotalSize = parsed.payloadOffset.toLong() + sourceByteCount.toLong() + assignmentsByteCount.toLong()
        require(bytes.size.toLong() == expectedTotalSize) {
            "Unexpected payload size: expected $expectedTotalSize bytes, got ${bytes.size}"
        }

        var offset = parsed.payloadOffset
        val sourceImg = bytes.copyOfRange(offset, offset + sourceByteCount)
        offset += sourceByteCount

        val assignments = IntArray(pixelCount)
        for (i in 0 until pixelCount) {
            val value = readIntLe(bytes, offset)
            require(value in 0 until pixelCount) {
                "Assignment index out of range at $i: $value (pixelCount=$pixelCount)"
            }
            assignments[i] = value
            offset += 4
        }

        return SavedPreset(
            id = header.id,
            preset = Preset(
                inner = UnprocessedPreset(
                    name = header.name,
                    width = header.width,
                    height = header.height,
                    sourceImg = sourceImg,
                ),
                assignments = assignments,
            ),
        )
    }

    private data class ParsedHeader(
        val header: PresetHeader,
        val payloadOffset: Int,
    )

    private fun parseHeader(bytes: ByteArray): ParsedHeader {
        require(bytes.size >= 24) { "Truncated HTSM header: ${bytes.size} bytes" }
        for (i in 0 until 4) {
            require(bytes[i] == MAGIC[i]) { "Invalid HTSM magic header" }
        }
        var offset = 4
        val version = readIntLe(bytes, offset)
        offset += 4
        require(version == VERSION) { "Unsupported HTSM version: $version" }

        val idLen = readIntLe(bytes, offset)
        offset += 4
        require(idLen >= 0 && offset.toLong() + idLen + 12 <= bytes.size.toLong()) {
            "Invalid or truncated id length: $idLen"
        }
        val id = bytes.decodeToString(startIndex = offset, endIndex = offset + idLen)
        offset += idLen

        val nameLen = readIntLe(bytes, offset)
        offset += 4
        require(nameLen >= 0 && offset.toLong() + nameLen + 8 <= bytes.size.toLong()) {
            "Invalid or truncated name length: $nameLen"
        }
        val name = bytes.decodeToString(startIndex = offset, endIndex = offset + nameLen)
        offset += nameLen

        val width = readIntLe(bytes, offset)
        offset += 4
        val height = readIntLe(bytes, offset)
        offset += 4
        require(width > 0 && height > 0) { "Invalid preset dimensions: ${width}x$height" }

        return ParsedHeader(
            header = PresetHeader(id = id, name = name, width = width, height = height),
            payloadOffset = offset,
        )
    }

    private fun writeIntLe(dst: ByteArray, offset: Int, value: Int): Int {
        dst[offset] = (value and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        dst[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        dst[offset + 3] = ((value ushr 24) and 0xFF).toByte()
        return offset + 4
    }

    private fun readIntLe(src: ByteArray, offset: Int): Int =
        (src[offset].toInt() and 0xFF) or
            ((src[offset + 1].toInt() and 0xFF) shl 8) or
            ((src[offset + 2].toInt() and 0xFF) shl 16) or
            ((src[offset + 3].toInt() and 0xFF) shl 24)
}
