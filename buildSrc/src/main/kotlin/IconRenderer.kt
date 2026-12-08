import java.awt.AlphaComposite
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import java.awt.geom.PathIterator
import java.util.Locale

internal object IconRenderer {

    data class VectorPath(val path: Path2D.Double, val fillColor: Color)
    data class VectorData(val vw: Double, val vh: Double, val paths: List<VectorPath>)

    fun parseColors(file: File): Map<String, Color> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("color")
        val map = mutableMapOf<String, Color>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            val name = el.getAttribute("name").trim()
            val value = el.textContent.trim()
            if (name.isNotEmpty() && value.startsWith("#")) {
                map[name] = parseHexColor(value)
            }
        }
        return map
    }

    fun parseVector(file: File, colors: Map<String, Color>): VectorData {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val root = doc.documentElement
        val vw = root.getAttribute("android:viewportWidth").toDouble()
        val vh = root.getAttribute("android:viewportHeight").toDouble()
        val collected = mutableListOf<VectorPath>()

        fun walk(el: Element, currentTx: AffineTransform) {
            val children = el.childNodes
            for (i in 0 until children.length) {
                val node = children.item(i) as? Element ?: continue
                when (node.tagName) {
                    "group" -> {
                        val px = node.getAttribute("android:pivotX").toDoubleOrNull() ?: 0.0
                        val py = node.getAttribute("android:pivotY").toDoubleOrNull() ?: 0.0
                        val tx = node.getAttribute("android:translateX").toDoubleOrNull() ?: 0.0
                        val ty = node.getAttribute("android:translateY").toDoubleOrNull() ?: 0.0
                        val sx = node.getAttribute("android:scaleX").toDoubleOrNull() ?: 1.0
                        val sy = node.getAttribute("android:scaleY").toDoubleOrNull() ?: 1.0
                        val rot = node.getAttribute("android:rotation").toDoubleOrNull() ?: 0.0

                        val groupTx = AffineTransform(currentTx).apply {
                            translate(px + tx, py + ty)
                            if (rot != 0.0) rotate(Math.toRadians(rot))
                            scale(sx, sy)
                            translate(-px, -py)
                        }
                        walk(node, groupTx)
                    }
                    "path" -> {
                        val d = node.getAttribute("android:pathData")
                        val fill = resolveColor(node.getAttribute("android:fillColor"), colors)
                        if (d.isNotBlank() && fill != null) {
                            val path = parsePathData(d)
                            path.transform(currentTx)
                            collected += VectorPath(path, fill)
                        }
                    }
                }
            }
        }

        walk(root, AffineTransform())
        return VectorData(vw, vh, collected)
    }

    fun renderPngBytes(
        vector: VectorData,
        bgColor: Color,
        size: Int,
        insetRatio: Double,
        cornerRadiusRatio: Double,
        circle: Boolean = false,
    ): ByteArray {
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

            val inset = size * insetRatio
            val innerSize = size - 2 * inset
            val maskShape = when {
                circle -> Ellipse2D.Double(inset, inset, innerSize, innerSize)
                cornerRadiusRatio > 0.0 -> {
                    val radius = innerSize * cornerRadiusRatio
                    RoundRectangle2D.Double(inset, inset, innerSize, innerSize, radius, radius)
                }
                else -> Rectangle2D.Double(inset, inset, innerSize, innerSize)
            }

            // Draw anti-aliased mask first, then composite icon contents with SrcIn for smooth edges.
            g.color = Color.WHITE
            g.fill(maskShape)
            g.composite = AlphaComposite.SrcIn

            g.color = bgColor
            g.fillRect(0, 0, size, size)

            // Adaptive Icon crops the 108dp canvas to its central 72dp (1.5x scale).
            val scaleX = (innerSize * 1.5) / vector.vw
            val scaleY = (innerSize * 1.5) / vector.vh
            val tx = AffineTransform().apply {
                translate(size / 2.0, size / 2.0)
                scale(scaleX, scaleY)
                translate(-vector.vw / 2.0, -vector.vh / 2.0)
            }
            g.transform(tx)

            for (vp in vector.paths) {
                g.color = vp.fillColor
                g.fill(vp.path)
            }
        } finally {
            g.dispose()
        }

        return ByteArrayOutputStream().use { out ->
            ImageIO.write(img, "PNG", out)
            out.toByteArray()
        }
    }

    fun writeIco(entries: List<Pair<Int, ByteArray>>, outFile: File) {
        val headerSize = 6
        val dirSize = 16 * entries.size
        var offset = headerSize + dirSize

        val totalSize = offset + entries.sumOf { it.second.size }
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)

        buf.putShort(0) // Reserved
        buf.putShort(1) // ICO type
        buf.putShort(entries.size.toShort())

        for ((size, png) in entries) {
            val dimByte = if (size >= 256) 0 else size
            buf.put(dimByte.toByte())
            buf.put(dimByte.toByte())
            buf.put(0) // Color palette count
            buf.put(0) // Reserved
            buf.putShort(1) // Color planes
            buf.putShort(32) // Bits per pixel
            buf.putInt(png.size)
            buf.putInt(offset)
            offset += png.size
        }

        for ((_, png) in entries) {
            buf.put(png)
        }

        outFile.parentFile?.mkdirs()
        outFile.writeBytes(buf.array())
    }

    fun writeIcns(chunks: List<Pair<String, ByteArray>>, outFile: File) {
        outFile.parentFile?.mkdirs()
        val bodySize = chunks.sumOf { 8 + it.second.size }
        DataOutputStream(outFile.outputStream().buffered()).use { out ->
            out.writeBytes("icns")
            out.writeInt(8 + bodySize)
            for ((osType, png) in chunks) {
                require(osType.length == 4) { "Invalid ICNS chunk type: $osType" }
                out.writeBytes(osType)
                out.writeInt(8 + png.size)
                out.write(png)
            }
        }
    }

    private fun parseHexColor(hex: String): Color {
        val raw = hex.removePrefix("#")
        return when (raw.length) {
            6 -> Color(raw.toInt(16))
            8 -> Color(
                raw.substring(2, 4).toInt(16),
                raw.substring(4, 6).toInt(16),
                raw.substring(6, 8).toInt(16),
                raw.substring(0, 2).toInt(16),
            )
            else -> error("Unsupported color format: $hex")
        }
    }

    private fun resolveColor(attr: String, colors: Map<String, Color>): Color? {
        if (attr.isBlank()) return null
        if (attr.startsWith("#")) return parseHexColor(attr)
        if (attr.startsWith("@color/")) return colors[attr.removePrefix("@color/")]
        return null
    }

    private fun parsePathData(d: String): Path2D.Double {
        val tokens = Regex("[MmLlHhVvCcSsQqTtZz]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?")
            .findAll(d)
            .map { it.value }
            .toList()

        val path = Path2D.Double(Path2D.WIND_NON_ZERO)
        var i = 0
        var cmd = ' '
        var curX = 0.0
        var curY = 0.0
        var startX = 0.0
        var startY = 0.0
        var lastCtrlX = 0.0
        var lastCtrlY = 0.0
        var lastCmd = ' '

        fun nextDouble() = tokens[i++].toDouble()

        while (i < tokens.size) {
            val tok = tokens[i]
            if (tok.length == 1 && tok[0].isLetter()) {
                cmd = tok[0]
                i++
                if (cmd == 'Z' || cmd == 'z') {
                    path.closePath()
                    curX = startX
                    curY = startY
                    lastCmd = cmd
                    continue
                }
            }

            when (cmd) {
                'M', 'm' -> {
                    val x = nextDouble() + if (cmd == 'm') curX else 0.0
                    val y = nextDouble() + if (cmd == 'm') curY else 0.0
                    path.moveTo(x, y)
                    curX = x; curY = y; startX = x; startY = y
                    cmd = if (cmd == 'm') 'l' else 'L'
                }
                'L', 'l' -> {
                    val x = nextDouble() + if (cmd == 'l') curX else 0.0
                    val y = nextDouble() + if (cmd == 'l') curY else 0.0
                    path.lineTo(x, y)
                    curX = x; curY = y
                }
                'H', 'h' -> {
                    val x = nextDouble() + if (cmd == 'h') curX else 0.0
                    path.lineTo(x, curY)
                    curX = x
                }
                'V', 'v' -> {
                    val y = nextDouble() + if (cmd == 'v') curY else 0.0
                    path.lineTo(curX, y)
                    curY = y
                }
                'C', 'c' -> {
                    val rel = cmd == 'c'
                    val x1 = nextDouble() + if (rel) curX else 0.0
                    val y1 = nextDouble() + if (rel) curY else 0.0
                    val x2 = nextDouble() + if (rel) curX else 0.0
                    val y2 = nextDouble() + if (rel) curY else 0.0
                    val x = nextDouble() + if (rel) curX else 0.0
                    val y = nextDouble() + if (rel) curY else 0.0
                    path.curveTo(x1, y1, x2, y2, x, y)
                    lastCtrlX = x2; lastCtrlY = y2; curX = x; curY = y
                }
                'S', 's' -> {
                    val rel = cmd == 's'
                    val x1 = if (lastCmd in "CcSs") 2 * curX - lastCtrlX else curX
                    val y1 = if (lastCmd in "CcSs") 2 * curY - lastCtrlY else curY
                    val x2 = nextDouble() + if (rel) curX else 0.0
                    val y2 = nextDouble() + if (rel) curY else 0.0
                    val x = nextDouble() + if (rel) curX else 0.0
                    val y = nextDouble() + if (rel) curY else 0.0
                    path.curveTo(x1, y1, x2, y2, x, y)
                    lastCtrlX = x2; lastCtrlY = y2; curX = x; curY = y
                }
                'Q', 'q' -> {
                    val rel = cmd == 'q'
                    val x1 = nextDouble() + if (rel) curX else 0.0
                    val y1 = nextDouble() + if (rel) curY else 0.0
                    val x = nextDouble() + if (rel) curX else 0.0
                    val y = nextDouble() + if (rel) curY else 0.0
                    path.quadTo(x1, y1, x, y)
                    lastCtrlX = x1; lastCtrlY = y1; curX = x; curY = y
                }
                'T', 't' -> {
                    val rel = cmd == 't'
                    val x1 = if (lastCmd in "QqTt") 2 * curX - lastCtrlX else curX
                    val y1 = if (lastCmd in "QqTt") 2 * curY - lastCtrlY else curY
                    val x = nextDouble() + if (rel) curX else 0.0
                    val y = nextDouble() + if (rel) curY else 0.0
                    path.quadTo(x1, y1, x, y)
                    lastCtrlX = x1; lastCtrlY = y1; curX = x; curY = y
                }
                else -> error("Unsupported SVG path command: $cmd")
            }
            lastCmd = cmd
        }
        return path
    }

    fun renderSvg(
    vector: VectorData,
    bgColor: Color,
    cropScale: Double = 1.5,
    ): String {
        val viewW = vector.vw / cropScale
        val viewH = vector.vh / cropScale
        val viewX = (vector.vw - viewW) / 2.0
        val viewY = (vector.vh - viewH) / 2.0

        val sb = StringBuilder()
        sb.appendLine(
            """<svg xmlns="http://www.w3.org/2000/svg" viewBox="${fmt(viewX)} ${fmt(viewY)} ${fmt(viewW)} ${fmt(viewH)}">"""
        )
        sb.appendLine(
            """  <rect x="${fmt(viewX)}" y="${fmt(viewY)}" width="${fmt(viewW)}" height="${fmt(viewH)}" fill="${toHex(bgColor)}"${opacityAttr(bgColor)} />"""
        )
        for (vp in vector.paths) {
            val d = pathToSvgData(vp.path)
            if (d.isNotEmpty()) {
                sb.appendLine(
                    """  <path d="$d" fill="${toHex(vp.fillColor)}"${opacityAttr(vp.fillColor)} />"""
                )
            }
        }
        sb.appendLine("</svg>")
        return sb.toString()
    }

    private fun pathToSvgData(path: Path2D.Double): String {
        val it = path.getPathIterator(null)
        val coords = DoubleArray(6)
        val sb = StringBuilder()
        while (!it.isDone) {
            if (sb.isNotEmpty()) sb.append(' ')
            when (it.currentSegment(coords)) {
                PathIterator.SEG_MOVETO -> sb.append("M${fmt(coords[0])} ${fmt(coords[1])}")
                PathIterator.SEG_LINETO -> sb.append("L${fmt(coords[0])} ${fmt(coords[1])}")
                PathIterator.SEG_QUADTO -> sb.append(
                    "Q${fmt(coords[0])} ${fmt(coords[1])} ${fmt(coords[2])} ${fmt(coords[3])}"
                )
                PathIterator.SEG_CUBICTO -> sb.append(
                    "C${fmt(coords[0])} ${fmt(coords[1])} ${fmt(coords[2])} ${fmt(coords[3])} ${fmt(coords[4])} ${fmt(coords[5])}"
                )
                PathIterator.SEG_CLOSE -> sb.append('Z')
            }
            it.next()
        }
        return sb.toString()
    }

    private fun toHex(c: Color): String = "#%02X%02X%02X".format(Locale.US, c.red, c.green, c.blue)

    private fun opacityAttr(c: Color): String =
        if (c.alpha < 255) """ fill-opacity="${fmt(c.alpha / 255.0)}"""" else ""

    private fun fmt(v: Double): String {
        val s = String.format(Locale.US, "%.3f", v).trimEnd('0').trimEnd('.')
        return if (s == "-0") "0" else s
    }
}
