package io.github.sor2171.hatsunemify.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.sor2171.hatsunemify.model.RgbImage
import kotlin.math.roundToInt

@Composable
fun MorphProgressDialog(
    presetName: String,
    progressFraction: Float,
    previewImage: RgbImage?,
    onCancel: () -> Unit,
) {
    val clamped = progressFraction.coerceIn(0f, 1f)
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Generating \"$presetName\"",
                    style = MaterialTheme.typography.titleMedium,
                )

                RgbImagePreview(
                    image = previewImage,
                    modifier = Modifier.size(220.dp),
                    placeholder = "Starting morph optimization...",
                    filterQuality = FilterQuality.None,
                )

                LinearProgressIndicator(
                    progress = { clamped },
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "${(clamped * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                )

                OutlinedButton(onClick = onCancel) {
                    Text("Cancel")
                }
            }
        }
    }
}
