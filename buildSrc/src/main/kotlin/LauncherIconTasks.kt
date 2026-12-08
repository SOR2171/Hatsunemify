import java.awt.Color
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

@CacheableTask
abstract class GenerateAndroidLauncherIconsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val foregroundXml: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val colorsXml: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val colors = IconRenderer.parseColors(colorsXml.get().asFile)
        val vector = IconRenderer.parseVector(foregroundXml.get().asFile, colors)
        val bgColor = colors["ic_launcher_background"] ?: Color(0xF2, 0xF8, 0xF8)

        val outRoot = outputDir.get().asFile
        outRoot.deleteRecursively()

        val densities = mapOf(
            "mipmap-mdpi" to 48,
            "mipmap-hdpi" to 72,
            "mipmap-xhdpi" to 96,
            "mipmap-xxhdpi" to 144,
            "mipmap-xxxhdpi" to 192,
        )

        for ((dirName, size) in densities) {
            val dir = outRoot.resolve(dirName).apply { mkdirs() }
            dir.resolve("ic_launcher.png").writeBytes(
                IconRenderer.renderPngBytes(
                    vector = vector,
                    bgColor = bgColor,
                    size = size,
                    insetRatio = 0.04,
                    cornerRadiusRatio = 0.22,
                    circle = false,
                )
            )
            dir.resolve("ic_launcher_round.png").writeBytes(
                IconRenderer.renderPngBytes(
                    vector = vector,
                    bgColor = bgColor,
                    size = size,
                    insetRatio = 0.04,
                    cornerRadiusRatio = 0.0,
                    circle = true,
                )
            )
        }
    }
}

@CacheableTask
abstract class GenerateDesktopIconsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val foregroundXml: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val colorsXml: RegularFileProperty

    @get:OutputFile
    abstract val windowsIco: RegularFileProperty

    @get:OutputFile
    abstract val macIcns: RegularFileProperty

    @get:OutputFile
    abstract val linuxPng: RegularFileProperty

    @get:OutputDirectory
    abstract val runtimeResDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val colors = IconRenderer.parseColors(colorsXml.get().asFile)
        val vector = IconRenderer.parseVector(foregroundXml.get().asFile, colors)
        val bgColor = colors["ic_launcher_background"] ?: Color(0xF2, 0xF8, 0xF8)

        fun roundedIcon(size: Int): ByteArray = IconRenderer.renderPngBytes(
            vector = vector,
            bgColor = bgColor,
            size = size,
            insetRatio = 0.0,
            cornerRadiusRatio = 0.22,
        )

        val icoSizes = listOf(16, 32, 48, 64, 128, 256)
        IconRenderer.writeIco(
            entries = icoSizes.map { it to roundedIcon(it) },
            outFile = windowsIco.get().asFile,
        )

        val icnsChunks = listOf(
            "ic11" to roundedIcon(32),
            "ic12" to roundedIcon(64),
            "ic07" to roundedIcon(128),
            "ic08" to roundedIcon(256),
            "ic09" to roundedIcon(512),
            "ic10" to roundedIcon(1024),
        )
        IconRenderer.writeIcns(
            chunks = icnsChunks,
            outFile = macIcns.get().asFile,
        )

        val png512 = roundedIcon(512)
        linuxPng.get().asFile.apply {
            parentFile?.mkdirs()
            writeBytes(png512)
        }

        val resOut = runtimeResDir.get().asFile
        resOut.deleteRecursively()
        resOut.mkdirs()
        resOut.resolve("app-icon.png").writeBytes(roundedIcon(256))
    }
}

@CacheableTask
abstract class GenerateWebIconsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val foregroundXml: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val colorsXml: RegularFileProperty

    @get:Input
    abstract val appName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val colors = IconRenderer.parseColors(colorsXml.get().asFile)
        val vector = IconRenderer.parseVector(foregroundXml.get().asFile, colors)
        val bgColor = colors["ic_launcher_background"] ?: Color(0xF2, 0xF8, 0xF8)
        val bgHex = "#%02X%02X%02X".format(bgColor.red, bgColor.green, bgColor.blue)

        val outRoot = outputDir.get().asFile
        outRoot.deleteRecursively()
        outRoot.mkdirs()

        fun roundedIcon(size: Int): ByteArray = IconRenderer.renderPngBytes(
            vector = vector,
            bgColor = bgColor,
            size = size,
            insetRatio = 0.0,
            cornerRadiusRatio = 0.22,
        )

        val png16 = roundedIcon(16)
        val png32 = roundedIcon(32)
        val png48 = roundedIcon(48)

        IconRenderer.writeIco(
            entries = listOf(16 to png16, 32 to png32, 48 to png48),
            outFile = outRoot.resolve("favicon.ico"),
        )
        outRoot.resolve("favicon-16x16.png").writeBytes(png16)
        outRoot.resolve("favicon-32x32.png").writeBytes(png32)

        // iOS Safari applies its own mask and renders transparent pixels as black, so keep apple-touch-icon opaque.
        outRoot.resolve("apple-touch-icon.png").writeBytes(
            IconRenderer.renderPngBytes(
                vector = vector,
                bgColor = bgColor,
                size = 180,
                insetRatio = 0.0,
                cornerRadiusRatio = 0.0,
            )
        )

        outRoot.resolve("android-chrome-192x192.png").writeBytes(roundedIcon(192))
        outRoot.resolve("android-chrome-512x512.png").writeBytes(roundedIcon(512))

        val name = appName.get()
        outRoot.resolve("site.webmanifest").writeText(
            """
            {
              "name": "$name",
              "short_name": "$name",
              "icons": [
                { "src": "android-chrome-192x192.png", "sizes": "192x192", "type": "image/png" },
                { "src": "android-chrome-512x512.png", "sizes": "512x512", "type": "image/png" }
              ],
              "theme_color": "$bgHex",
              "background_color": "$bgHex",
              "display": "standalone"
            }
            """.trimIndent() + "\n"
        )
    }
}

@CacheableTask
abstract class GenerateReadmeLogoTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val foregroundXml: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val colorsXml: RegularFileProperty

    @get:OutputFile
    abstract val outputSvg: RegularFileProperty

    @TaskAction
    fun generate() {
        val colors = IconRenderer.parseColors(colorsXml.get().asFile)
        val vector = IconRenderer.parseVector(foregroundXml.get().asFile, colors)
        val bgColor = colors["ic_launcher_background"] ?: Color(0xF2, 0xF8, 0xF8)

        val svg = IconRenderer.renderSvg(
            vector = vector,
            bgColor = bgColor,
            cropScale = 1.5, // 自适应图标 108 -> 72 的居中裁剪，不需要裁就改 1.0
        )

        outputSvg.get().asFile.apply {
            parentFile?.mkdirs()
            writeText(svg)
        }
    }
}