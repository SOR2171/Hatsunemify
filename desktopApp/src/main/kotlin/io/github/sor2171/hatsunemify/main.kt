package io.github.sor2171.hatsunemify

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import javax.imageio.ImageIO

fun main() = application {
    val windowIcon = Thread.currentThread().contextClassLoader
        .getResourceAsStream("app-icon.png")
        ?.use { stream -> BitmapPainter(ImageIO.read(stream).toComposeImageBitmap()) }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Hatsunemify",
        icon = windowIcon,
    ) {
        App()
    }
}
