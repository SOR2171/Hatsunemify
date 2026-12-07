package io.github.sor2171.hatsunemify.resources

import androidx.compose.ui.graphics.toPixelMap
import hatsunemify.shared.generated.resources.Res
import io.github.sor2171.hatsunemify.model.Preset
import io.github.sor2171.hatsunemify.model.RgbImage
import io.github.sor2171.hatsunemify.model.UnprocessedPreset
import io.github.sor2171.hatsunemify.model.WeightMap
import org.jetbrains.compose.resources.decodeToImageBitmap

object DefaultAssets {
    const val TARGET_256_PATH = "files/target256.png"
    const val WEIGHTS_256_PATH = "files/weights256.png"

    val BUILT_IN_PRESET_NAMES: List<String> = listOf(
        "wisetree",
        "blackhole",
        "cat",
        "cat2",
        "colorful",
    )

    suspend fun loadDefaultTarget(
        decodePng: (ByteArray) -> RgbImage = ::decodePngToRgb,
    ): RgbImage = decodePng(Res.readBytes(TARGET_256_PATH))

    suspend fun loadDefaultWeights(
        decodePng: (ByteArray) -> RgbImage = ::decodePngToRgb,
    ): WeightMap = WeightMap.fromRedChannel(decodePng(Res.readBytes(WEIGHTS_256_PATH)))

    suspend fun loadBuiltInPreset(
        name: String,
        decodePng: (ByteArray) -> RgbImage = ::decodePngToRgb,
    ): Preset {
        val sourceBytes = Res.readBytes("files/presets/$name/source.png")
        val sourceRgb = decodePng(sourceBytes)
        val assignmentsJson = Res.readBytes("files/presets/$name/assignments.json").decodeToString()
        val assignments = parseAssignmentsJson(assignmentsJson)
        require(assignments.size == sourceRgb.width * sourceRgb.height) {
            "Preset $name assignment count (${assignments.size}) does not match pixel count (${sourceRgb.width * sourceRgb.height})"
        }
        return Preset(
            inner = UnprocessedPreset(
                name = name,
                width = sourceRgb.width,
                height = sourceRgb.height,
                sourceImg = sourceRgb.rgb,
            ),
            assignments = assignments,
        )
    }

    suspend fun loadAllBuiltInPresets(
        decodePng: (ByteArray) -> RgbImage = ::decodePngToRgb,
    ): List<Preset> = BUILT_IN_PRESET_NAMES.map { loadBuiltInPreset(it, decodePng) }
}

fun decodePngToRgb(bytes: ByteArray): RgbImage {
    val bitmap = bytes.decodeToImageBitmap()
    val pixelMap = bitmap.toPixelMap()
    val width = pixelMap.width
    val height = pixelMap.height
    val rgb = ByteArray(width * height * 3)
    var outIdx = 0
    for (y in 0 until height) {
        for (x in 0 until width) {
            val argb = pixelMap.buffer[y * pixelMap.stride + x]
            rgb[outIdx++] = ((argb shr 16) and 0xFF).toByte()
            rgb[outIdx++] = ((argb shr 8) and 0xFF).toByte()
            rgb[outIdx++] = (argb and 0xFF).toByte()
        }
    }
    return RgbImage(width, height, rgb)
}

fun parseAssignmentsJson(jsonText: String): IntArray {
    val trimmed = jsonText.trim()
    require(trimmed.startsWith('[') && trimmed.endsWith(']')) {
        "Expected JSON array of integers"
    }
    val inner = trimmed.substring(1, trimmed.length - 1).trim()
    if (inner.isEmpty()) return IntArray(0)

    var count = 1
    for (i in inner.indices) {
        if (inner[i] == ',') count++
    }
    val result = IntArray(count)
    var idx = 0
    var current = 0
    var hasDigit = false
    for (i in inner.indices) {
        val ch = inner[i]
        when {
            ch in '0'..'9' -> {
                current = current * 10 + (ch - '0')
                hasDigit = true
            }
            ch == ',' -> {
                require(hasDigit) { "Empty element in assignments JSON at index $idx" }
                result[idx++] = current
                current = 0
                hasDigit = false
            }
            ch.isWhitespace() -> Unit
            else -> throw IllegalArgumentException("Unexpected character '$ch' in assignments JSON")
        }
    }
    require(hasDigit) { "Trailing comma in assignments JSON" }
    result[idx] = current
    return result
}
