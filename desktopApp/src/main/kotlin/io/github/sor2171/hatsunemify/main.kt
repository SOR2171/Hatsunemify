package io.github.sor2171.hatsunemify

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Hatsunemify",
    ) {
        App()
    }
}
