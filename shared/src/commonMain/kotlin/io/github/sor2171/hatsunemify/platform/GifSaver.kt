package io.github.sor2171.hatsunemify.platform

import androidx.compose.runtime.Composable

interface GifSaver {
    fun save(suggestedFileName: String, gifBytes: ByteArray)
}

@Composable
expect fun rememberGifSaver(
    onSaved: (String) -> Unit,
    onError: (String) -> Unit,
): GifSaver
