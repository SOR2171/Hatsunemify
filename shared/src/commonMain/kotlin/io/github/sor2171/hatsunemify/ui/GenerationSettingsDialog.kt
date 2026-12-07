package io.github.sor2171.hatsunemify.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.sor2171.hatsunemify.model.Algorithm
import io.github.sor2171.hatsunemify.model.CropScale
import io.github.sor2171.hatsunemify.model.GenerationSettings
import io.github.sor2171.hatsunemify.model.RgbImage
import io.github.sor2171.hatsunemify.model.blendRgbOverlay
import io.github.sor2171.hatsunemify.platform.rememberImagePicker
import kotlin.math.roundToInt

private val RESOLUTION_OPTIONS = listOf(64, 96, 128, 192, 256)
private const val PREVIEW_SIDE = 128

@Composable
fun GenerationSettingsDialog(
    defaultTarget: RgbImage?,
    onDismiss: () -> Unit,
    onGenerate: (sourceImage: RgbImage, settings: GenerationSettings) -> Unit,
) {
    var presetName by remember { mutableStateOf("My Morph") }
    var nameEditedByUser by remember { mutableStateOf(false) }

    var sourceImage by remember { mutableStateOf<RgbImage?>(null) }
    var sourceCrop by remember { mutableStateOf(CropScale()) }

    var customTarget by remember { mutableStateOf<RgbImage?>(null) }
    var targetCrop by remember { mutableStateOf(CropScale()) }

    var overlayAlpha by remember { mutableFloatStateOf(0.5f) }
    var sidelen by remember { mutableIntStateOf(128) }
    var proximityImportance by remember { mutableIntStateOf(13) }
    var algorithm by remember { mutableStateOf(Algorithm.GENETIC) }
    var pickerError by remember { mutableStateOf<String?>(null) }

    val sourcePicker = rememberImagePicker(
        onImagePicked = { picked ->
            pickerError = null
            sourceImage = picked.image
            sourceCrop = CropScale()
            if (!nameEditedByUser) {
                val baseName = picked.name.substringBeforeLast('.').trim()
                if (baseName.isNotEmpty()) {
                    presetName = baseName
                }
            }
        },
        onError = { err -> pickerError = err },
    )

    val targetPicker = rememberImagePicker(
        onImagePicked = { picked ->
            pickerError = null
            customTarget = picked.image
            targetCrop = CropScale()
        },
        onError = { err -> pickerError = err },
    )

    val activeTarget = customTarget ?: defaultTarget

    val croppedSourcePreview = remember(sourceImage, sourceCrop) {
        sourceImage?.let { sourceCrop.apply(it, PREVIEW_SIDE) }
    }
    val croppedTargetPreview = remember(activeTarget, targetCrop) {
        activeTarget?.let { targetCrop.apply(it, PREVIEW_SIDE) }
    }
    val overlayPreview = remember(croppedSourcePreview, croppedTargetPreview, overlayAlpha) {
        if (croppedSourcePreview != null && croppedTargetPreview != null) {
            blendRgbOverlay(croppedSourcePreview, croppedTargetPreview, overlayAlpha)
        } else {
            null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .widthIn(max = 760.dp)
                .heightIn(max = 860.dp),
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "New Morph",
                    style = MaterialTheme.typography.headlineSmall,
                )

                OutlinedTextField(
                    value = presetName,
                    onValueChange = {
                        presetName = it
                        nameEditedByUser = true
                    },
                    label = { Text("Preset Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (pickerError != null) {
                    Text(
                        text = pickerError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                // Source image & crop controls
                ImageCropSection(
                    title = "Source Image",
                    preview = croppedSourcePreview,
                    placeholder = "Pick source image",
                    cropScale = sourceCrop,
                    onCropChange = { sourceCrop = it },
                    actions = {
                        Button(onClick = { sourcePicker.launch() }) {
                            Text(if (sourceImage == null) "Pick Source" else "Change Source")
                        }
                        TextButton(onClick = { sourceCrop = CropScale() }) {
                            Text("Reset")
                        }
                    },
                )

                // Target image & crop controls
                ImageCropSection(
                    title = if (customTarget == null) "Target Image (Default: Hatsune Miku)" else "Target Image (Custom)",
                    preview = croppedTargetPreview,
                    placeholder = "Loading default target...",
                    cropScale = targetCrop,
                    onCropChange = { targetCrop = it },
                    actions = {
                        if (customTarget != null) {
                            OutlinedButton(
                                onClick = {
                                    customTarget = null
                                    targetCrop = CropScale()
                                },
                            ) {
                                Text("Use Default")
                            }
                        }
                        OutlinedButton(onClick = { targetPicker.launch() }) {
                            Text("Pick Custom Target")
                        }
                        TextButton(onClick = { targetCrop = CropScale() }) {
                            Text("Reset")
                        }
                    },
                )

                // Overlay alignment preview
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RgbImagePreview(
                            image = overlayPreview,
                            modifier = Modifier.size(112.dp),
                            placeholder = "Overlay preview",
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Overlay Alignment Preview",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Target Opacity: ${(overlayAlpha * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Slider(
                                value = overlayAlpha,
                                onValueChange = { overlayAlpha = it },
                                valueRange = 0f..1f,
                            )
                        }
                    }
                }

                HorizontalDivider()

                // Resolution selection
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Resolution (${sidelen}x$sidelen)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (option in RESOLUTION_OPTIONS) {
                            FilterChip(
                                selected = sidelen == option,
                                onClick = { sidelen = option },
                                label = { Text("${option}px") },
                            )
                        }
                    }
                }

                // Proximity Importance
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Proximity Importance: $proximityImportance",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Slider(
                        value = proximityImportance.toFloat(),
                        onValueChange = { proximityImportance = it.roundToInt().coerceIn(1, 50) },
                        valueRange = 1f..50f,
                    )
                }

                // Algorithm selection
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Algorithm",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = algorithm == Algorithm.GENETIC,
                            onClick = { algorithm = Algorithm.GENETIC },
                            label = { Text("Genetic (Fast)") },
                        )
                        FilterChip(
                            selected = algorithm == Algorithm.OPTIMAL,
                            onClick = { algorithm = Algorithm.OPTIMAL },
                            label = { Text("Optimal (Exact)") },
                        )
                    }
                    if (algorithm == Algorithm.OPTIMAL && sidelen > 64) {
                        Text(
                            text = "Optimal (Hungarian) is O(n^3) and best suited for <= 64px.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }

                // Dialog actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = sourceImage != null && activeTarget != null && presetName.isNotBlank(),
                        onClick = {
                            val src = sourceImage ?: return@Button
                            val settings = GenerationSettings(
                                id = "",
                                name = presetName.trim(),
                                proximityImportance = proximityImportance.toLong(),
                                algorithm = algorithm,
                                sidelen = sidelen,
                                customTarget = customTarget,
                                targetCropScale = targetCrop,
                                sourceCropScale = sourceCrop,
                            )
                            onGenerate(src, settings)
                        },
                    ) {
                        Text("Generate")
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageCropSection(
    title: String,
    preview: RgbImage?,
    placeholder: String,
    cropScale: CropScale,
    onCropChange: (CropScale) -> Unit,
    actions: @Composable () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions()
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RgbImagePreview(
                    image = preview,
                    modifier = Modifier.size(112.dp),
                    placeholder = placeholder,
                )
                Column(modifier = Modifier.weight(1f)) {
                    LabeledSlider(
                        label = "Zoom: ${formatOneDecimal(cropScale.scale)}x",
                        value = cropScale.scale,
                        valueRange = 1f..4f,
                        onValueChange = { onCropChange(cropScale.copy(scale = it)) },
                    )
                    LabeledSlider(
                        label = "Offset X: ${formatTwoDecimals(cropScale.x)}",
                        value = cropScale.x,
                        valueRange = -1f..1f,
                        onValueChange = { onCropChange(cropScale.copy(x = it)) },
                    )
                    LabeledSlider(
                        label = "Offset Y: ${formatTwoDecimals(cropScale.y)}",
                        value = cropScale.y,
                        valueRange = -1f..1f,
                        onValueChange = { onCropChange(cropScale.copy(y = it)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
    )
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
    )
}

private fun formatOneDecimal(value: Float): String {
    val scaled = (value * 10f).roundToInt()
    val whole = scaled / 10
    val frac = kotlin.math.abs(scaled % 10)
    return "$whole.$frac"
}

private fun formatTwoDecimals(value: Float): String {
    val scaled = (value * 100f).roundToInt()
    val sign = if (scaled < 0) "-" else ""
    val absScaled = kotlin.math.abs(scaled)
    val whole = absScaled / 100
    val frac = absScaled % 100
    val fracStr = if (frac < 10) "0$frac" else "$frac"
    return "$sign$whole.$fracStr"
}
