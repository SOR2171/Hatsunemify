package io.github.sor2171.hatsunemify.gif

/**
 * Pure KMP GIF89a encoder with 256-color Global Color Table and 8-bit LZW compression.
 */
class GifEncoder(
    val width: Int,
    val height: Int,
    paletteRgb: ByteArray,
    loopCount: Int = 0,
) {
    private var buf = ByteArray(64 * 1024)
    private var size = 0
    private var finished = false

    private val htKey = IntArray(HASH_TABLE_SIZE) { -1 }
    private val htCode = IntArray(HASH_TABLE_SIZE)
    private val subBlock = ByteArray(256)
    private var subBlockLen = 0
    private var bitAccum = 0
    private var bitCount = 0

    val currentByteSize: Int
        get() = size

    init {
        require(width in 1..65535 && height in 1..65535) {
            "GIF dimensions must be in 1..65535: ${width}x$height"
        }
        require(paletteRgb.size == MedianCutPalette.PALETTE_BYTE_SIZE) {
            "Expected ${MedianCutPalette.PALETTE_BYTE_SIZE} palette bytes, got ${paletteRgb.size}"
        }

        // GIF89a Header
        writeAscii("GIF89a")

        // Logical Screen Descriptor: 256-color Global Color Table (0xF7)
        writeU16LE(width)
        writeU16LE(height)
        writeByte(0xF7)
        writeByte(0x00)
        writeByte(0x00)

        // Global Color Table (256 * 3 bytes)
        writeBytes(paletteRgb)

        // Netscape 2.0 Application Extension for looping animation
        if (loopCount >= 0) {
            writeByte(0x21)
            writeByte(0xFF)
            writeByte(0x0B)
            writeAscii("NETSCAPE2.0")
            writeByte(0x03)
            writeByte(0x01)
            writeU16LE(loopCount.coerceIn(0, 65535))
            writeByte(0x00)
        }
    }

    fun addFrame(indexedPixels: ByteArray, delayCentiseconds: Int) {
        check(!finished) { "GifEncoder has already finished" }
        require(indexedPixels.size == width * height) {
            "Expected ${width * height} indexed pixels, got ${indexedPixels.size}"
        }
        require(delayCentiseconds in 0..65535) {
            "delayCentiseconds must be in 0..65535, got $delayCentiseconds"
        }

        // Graphic Control Extension
        writeByte(0x21)
        writeByte(0xF9)
        writeByte(0x04)
        writeByte(0x00)
        writeU16LE(delayCentiseconds)
        writeByte(0x00)
        writeByte(0x00)

        // Image Descriptor
        writeByte(0x2C)
        writeU16LE(0)
        writeU16LE(0)
        writeU16LE(width)
        writeU16LE(height)
        writeByte(0x00)

        // LZW Minimum Code Size = 8
        writeByte(MIN_CODE_SIZE)
        encodeLzw(indexedPixels)
    }

    fun finish(): ByteArray {
        check(!finished) { "GifEncoder has already finished" }
        finished = true
        writeByte(0x3B)
        return buf.copyOf(size)
    }

    private fun encodeLzw(indexedPixels: ByteArray) {
        htKey.fill(-1)
        subBlockLen = 0
        bitAccum = 0
        bitCount = 0

        var codeSize = INITIAL_CODE_SIZE
        var nextCode = FIRST_FREE_CODE
        emitCode(CLEAR_CODE, codeSize)

        var prefix = indexedPixels[0].toInt() and 0xFF
        for (i in 1 until indexedPixels.size) {
            val k = indexedPixels[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            var slot = ((prefix shl 5) xor k) % HASH_TABLE_SIZE
            if (slot < 0) slot += HASH_TABLE_SIZE

            var found = false
            while (true) {
                val existing = htKey[slot]
                if (existing == key) {
                    prefix = htCode[slot]
                    found = true
                    break
                }
                if (existing == -1) {
                    break
                }
                slot++
                if (slot >= HASH_TABLE_SIZE) slot = 0
            }

            if (!found) {
                emitCode(prefix, codeSize)
                if (nextCode < MAX_LZW_CODES) {
                    htKey[slot] = key
                    htCode[slot] = nextCode
                    if (nextCode == (1 shl codeSize) && codeSize < MAX_CODE_SIZE) {
                        codeSize++
                    }
                    nextCode++
                } else {
                    emitCode(CLEAR_CODE, codeSize)
                    htKey.fill(-1)
                    nextCode = FIRST_FREE_CODE
                    codeSize = INITIAL_CODE_SIZE
                }
                prefix = k
            }
        }

        emitCode(prefix, codeSize)
        emitCode(EOI_CODE, codeSize)
        flushBits()
        flushSubBlock()
        writeByte(0x00) // Block terminator
    }

    private fun emitCode(code: Int, codeSize: Int) {
        bitAccum = bitAccum or (code shl bitCount)
        bitCount += codeSize
        while (bitCount >= 8) {
            writeSubBlockByte(bitAccum and 0xFF)
            bitAccum = bitAccum ushr 8
            bitCount -= 8
        }
    }

    private fun flushBits() {
        if (bitCount > 0) {
            writeSubBlockByte(bitAccum and 0xFF)
            bitAccum = 0
            bitCount = 0
        }
    }

    private fun writeSubBlockByte(value: Int) {
        subBlock[++subBlockLen] = value.toByte()
        if (subBlockLen == 255) {
            flushSubBlock()
        }
    }

    private fun flushSubBlock() {
        if (subBlockLen > 0) {
            subBlock[0] = subBlockLen.toByte()
            ensureCapacity(subBlockLen + 1)
            subBlock.copyInto(buf, destinationOffset = size, startIndex = 0, endIndex = subBlockLen + 1)
            size += subBlockLen + 1
            subBlockLen = 0
        }
    }

    private fun ensureCapacity(additional: Int) {
        val needed = size + additional
        if (needed <= buf.size) return
        var newCap = buf.size * 2
        while (newCap < needed) {
            newCap *= 2
        }
        buf = buf.copyOf(newCap)
    }

    private fun writeByte(value: Int) {
        ensureCapacity(1)
        buf[size++] = value.toByte()
    }

    private fun writeU16LE(value: Int) {
        ensureCapacity(2)
        buf[size++] = (value and 0xFF).toByte()
        buf[size++] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun writeBytes(bytes: ByteArray) {
        ensureCapacity(bytes.size)
        bytes.copyInto(buf, destinationOffset = size)
        size += bytes.size
    }

    private fun writeAscii(text: String) {
        ensureCapacity(text.length)
        for (i in text.indices) {
            buf[size++] = text[i].code.toByte()
        }
    }

    private companion object {
        const val MIN_CODE_SIZE = 8
        const val INITIAL_CODE_SIZE = 9
        const val MAX_CODE_SIZE = 12
        const val CLEAR_CODE = 256
        const val EOI_CODE = 257
        const val FIRST_FREE_CODE = 258
        const val MAX_LZW_CODES = 4096
        const val HASH_TABLE_SIZE = 5003
    }
}
