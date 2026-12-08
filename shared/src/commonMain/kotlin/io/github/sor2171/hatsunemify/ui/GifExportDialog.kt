package io.github.sor2171.hatsunemify.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlin.math.roundToInt

sealed interface GifExportUiState {
    data object Idle : GifExportUiState

    data class Encoding(
        val currentFrame: Int,
        val totalFrames: Int,
    ) : GifExportUiState

    data class Ready(
        val fileName: String,
        val bytes: ByteArray,
        val savedMessage: String? = null,
    ) : GifExportUiState {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false

            other as Ready

            if (fileName != other.fileName) return false
            if (!bytes.contentEquals(other.bytes)) return false
            if (savedMessage != other.savedMessage) return false

            return true
        }

        override fun hashCode(): Int {
            var result = fileName.hashCode()
            result = 31 * result + bytes.contentHashCode()
            result = 31 * result + savedMessage.hashCode()
            return result
        }
    }

    data class Error(
        val message: String,
    ) : GifExportUiState
}

@Composable
fun GifExportDialog(
    state: GifExportUiState,
    onCancel: () -> Unit,
    onSave: (fileName: String, bytes: ByteArray) -> Unit,
    onDismiss: () -> Unit,
) {
    if (state == GifExportUiState.Idle) return

    val canDismissOutside = state !is GifExportUiState.Encoding
    Dialog(
        onDismissRequest = {
            if (canDismissOutside) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = canDismissOutside,
            dismissOnClickOutside = canDismissOutside,
        ),
    ) {
        Surface(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 580.dp)
                .fillMaxWidth()
                .heightIn(max = 840.dp),
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (state) {
                    GifExportUiState.Idle -> Unit
                    is GifExportUiState.Encoding -> {
                        val fraction = if (state.totalFrames > 0) {
                            (state.currentFrame.toFloat() / state.totalFrames.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        Text(
                            text = "Exporting GIF",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "Encoding frame ${state.currentFrame} / ${state.totalFrames}...",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        OutlinedButton(onClick = onCancel) {
                            Text("Cancel")
                        }
                    }
                    is GifExportUiState.Ready -> {
                        Text(
                            text = "GIF Ready",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "${state.fileName} (${formatByteSize(state.bytes.size)})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.savedMessage != null) {
                            Text(
                                text = "Saved: ${state.savedMessage}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(onClick = { onSave(state.fileName, state.bytes) }) {
                                Text("Save GIF")
                            }
                            OutlinedButton(onClick = onDismiss) {
                                Text("Close")
                            }
                        }
                    }
                    is GifExportUiState.Error -> {
                        Text(
                            text = "GIF Export Failed",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(onClick = onDismiss) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }
}

private fun formatByteSize(bytes: Int): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${formatOneDecimal(kb)} KB"
    val mb = kb / 1024.0
    return "${formatOneDecimal(mb)} MB"
}

private fun formatOneDecimal(value: Double): String {
    val scaled = (value * 10.0).roundToInt()
    val whole = scaled / 10
    val frac = abs(scaled % 10)
    return "$whole.$frac"
}
