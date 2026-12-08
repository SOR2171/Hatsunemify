package io.github.sor2171.hatsunemify.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.sor2171.hatsunemify.model.Algorithm
import io.github.sor2171.hatsunemify.model.CropScale
import io.github.sor2171.hatsunemify.model.GenerationSettings
import io.github.sor2171.hatsunemify.model.RgbImage
import io.github.sor2171.hatsunemify.model.blendRgbOverlay
import io.github.sor2171.hatsunemify.platform.rememberImagePicker
import kotlin.math.abs
import kotlin.math.roundToInt

private val RESOLUTION_OPTIONS = listOf(64, 96, 128, 192, 256)
private const val PREVIEW_SIDE = 160

private enum class StudioTab(val label: String) {
    SOURCE("Source"),
    TARGET("Target"),
    OVERLAY("Overlay"),
}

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

    var activeTab by remember { mutableStateOf(StudioTab.SOURCE) }
    var overlayAlpha by remember { mutableFloatStateOf(0.5f) }
    var showAdvanced by remember { mutableStateOf(false) }
    var sideLen by remember { mutableIntStateOf(128) }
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .heightIn(max = 840.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "New Morph",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Pick images, align framing, and generate",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = HatsunemifyIcons.Close,
                                contentDescription = "Close",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = presetName,
                        onValueChange = {
                            presetName = it
                            nameEditedByUser = true
                        },
                        label = { Text("Preset Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (pickerError != null) {
                        Text(
                            text = pickerError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    // Alignment Studio Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            // Segmented Studio Switcher
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    for (tab in StudioTab.entries) {
                                        val selected = activeTab == tab
                                        Surface(
                                            onClick = { activeTab = tab },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(9.dp),
                                            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                                            shadowElevation = if (selected) 1.dp else 0.dp,
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = tab.label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Preview + Controls
                            val editingTarget = activeTab == StudioTab.TARGET
                            val currentCrop = if (editingTarget) targetCrop else sourceCrop
                            val currentPreview = when (activeTab) {
                                StudioTab.SOURCE -> croppedSourcePreview
                                StudioTab.TARGET -> croppedTargetPreview
                                StudioTab.OVERLAY -> overlayPreview
                            }
                            val currentPlaceholder = when (activeTab) {
                                StudioTab.SOURCE -> "Pick source image"
                                StudioTab.TARGET -> "Loading default Miku..."
                                StudioTab.OVERLAY -> "Pick source image\nto preview alignment"
                            }

                            val latestCrop by rememberUpdatedState(currentCrop)
                            val latestOnCropChange by rememberUpdatedState<(CropScale) -> Unit> { updated ->
                                if (editingTarget) {
                                    targetCrop = updated
                                } else {
                                    sourceCrop = updated
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant
                                        ),
                                    ) {
                                        RgbImagePreview(
                                            image = currentPreview,
                                            placeholder = currentPlaceholder,
                                            modifier = Modifier
                                                .padding(6.dp)
                                                .size(164.dp)
                                                .pointerInput(activeTab) {
                                                    detectDragGestures { change, dragAmount ->
                                                        change.consume()
                                                        val side =
                                                            size.width.coerceAtLeast(1).toFloat()
                                                        // If drag direction feels inverted for your CropScale.apply, swap -/+ below.
                                                        val dx = (dragAmount.x / side) * 1.6f
                                                        val dy = (dragAmount.y / side) * 1.6f
                                                        val cur = latestCrop
                                                        latestOnCropChange(
                                                            cur.copy(
                                                                x = (cur.x - dx).coerceIn(-1f, 1f),
                                                                y = (cur.y - dy).coerceIn(-1f, 1f),
                                                            ),
                                                        )
                                                    }
                                                },
                                        )
                                    }
                                    Text(
                                        text = if (activeTab == StudioTab.OVERLAY) {
                                            "Drag to align source"
                                        } else {
                                            "Drag image to pan"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // Contextual Picker Actions
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        when (activeTab) {
                                            StudioTab.SOURCE -> {
                                                Button(
                                                    onClick = { sourcePicker.launch() },
                                                    contentPadding = PaddingValues(
                                                        horizontal = 14.dp,
                                                        vertical = 8.dp
                                                    ),
                                                    shape = RoundedCornerShape(10.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = HatsunemifyIcons.Image,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(if (sourceImage == null) "Pick Source" else "Change")
                                                }
                                                TextButton(onClick = { sourceCrop = CropScale() }) {
                                                    Text("Reset")
                                                }
                                            }

                                            StudioTab.TARGET -> {
                                                FilledTonalButton(
                                                    onClick = { targetPicker.launch() },
                                                    contentPadding = PaddingValues(
                                                        horizontal = 14.dp,
                                                        vertical = 8.dp
                                                    ),
                                                    shape = RoundedCornerShape(10.dp),
                                                ) {
                                                    Text("Custom Target")
                                                }
                                                if (customTarget != null) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            customTarget = null
                                                            targetCrop = CropScale()
                                                        },
                                                        contentPadding = PaddingValues(
                                                            horizontal = 12.dp,
                                                            vertical = 8.dp
                                                        ),
                                                        shape = RoundedCornerShape(10.dp),
                                                    ) {
                                                        Text("Default Miku")
                                                    }
                                                }
                                                TextButton(onClick = { targetCrop = CropScale() }) {
                                                    Text("Reset")
                                                }
                                            }

                                            StudioTab.OVERLAY -> {
                                                Text(
                                                    text = "Adjust source crop against target",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }

                                    if (activeTab == StudioTab.OVERLAY) {
                                        CompactSlider(
                                            label = "Target Opacity",
                                            valueLabel = "${(overlayAlpha * 100f).roundToInt()}%",
                                            value = overlayAlpha,
                                            valueRange = 0f..1f,
                                            onValueChange = { overlayAlpha = it },
                                        )
                                    }

                                    CompactSlider(
                                        label = if (editingTarget) "Target Zoom" else "Zoom",
                                        valueLabel = "${formatOneDecimal(currentCrop.scale)}x",
                                        value = currentCrop.scale,
                                        valueRange = 1f..4f,
                                        onValueChange = { latestOnCropChange(currentCrop.copy(scale = it)) },
                                    )
                                    CompactSlider(
                                        label = "Offset X",
                                        valueLabel = formatTwoDecimals(currentCrop.x),
                                        value = currentCrop.x,
                                        valueRange = -1f..1f,
                                        onValueChange = { latestOnCropChange(currentCrop.copy(x = it)) },
                                    )
                                    CompactSlider(
                                        label = "Offset Y",
                                        valueLabel = formatTwoDecimals(currentCrop.y),
                                        value = currentCrop.y,
                                        valueRange = -1f..1f,
                                        onValueChange = { latestOnCropChange(currentCrop.copy(y = it)) },
                                    )
                                }
                            }
                        }
                    }

                    // Collapsible Advanced Settings
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                onClick = { showAdvanced = !showAdvanced },
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = HatsunemifyIcons.Tune,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Column {
                                            Text(
                                                text = "Advanced Settings",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = "${sideLen}px · ${if (algorithm == Algorithm.GENETIC) "Genetic" else "Optimal"} · Proximity $proximityImportance",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = if (showAdvanced) HatsunemifyIcons.ChevronUp else HatsunemifyIcons.ChevronDown,
                                        contentDescription = if (showAdvanced) "Collapse" else "Expand",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            if (showAdvanced) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Resolution (${sideLen}x$sideLen)",
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            for (option in RESOLUTION_OPTIONS) {
                                                FilterChip(
                                                    selected = sideLen == option,
                                                    onClick = { sideLen = option },
                                                    label = { Text("${option}px") },
                                                )
                                            }
                                        }
                                    }

                                    CompactSlider(
                                        label = "Proximity Importance",
                                        valueLabel = "$proximityImportance",
                                        value = proximityImportance.toFloat(),
                                        valueRange = 1f..50f,
                                        onValueChange = {
                                            proximityImportance = it.roundToInt().coerceIn(1, 50)
                                        },
                                    )

                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Algorithm",
                                            style = MaterialTheme.typography.labelLarge,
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
                                        if (algorithm == Algorithm.OPTIMAL && sideLen > 64) {
                                            Text(
                                                text = "Optimal (Hungarian) is O(n^3) and best suited for <= 64px.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.tertiary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Dialog Footer Actions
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
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            onClick = {
                                val src = sourceImage ?: return@Button
                                val settings = GenerationSettings(
                                    id = "",
                                    name = presetName.trim(),
                                    proximityImportance = proximityImportance.toLong(),
                                    algorithm = algorithm,
                                    sidelen = sideLen,
                                    customTarget = customTarget,
                                    targetCropScale = targetCrop,
                                    sourceCropScale = sourceCrop,
                                )
                                onGenerate(src, settings)
                            },
                        ) {
                            Text("Generate Morph", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSlider(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    steps: Int = 0,
) {
    val sliderState = rememberSliderState(
        value = value,
        steps = steps,
        trackRange = valueRange,
    )

    LaunchedEffect(value, valueRange) {
        val coerced = value.coerceIn(valueRange.start, valueRange.endInclusive)
        if (sliderState.value != coerced) {
            sliderState.value = coerced
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Slider(
            state = sliderState,
            onValueChange = { newValue ->
                sliderState.value = newValue
                onValueChange(newValue)
            },
        )
    }
}

private fun formatOneDecimal(value: Float): String {
    val scaled = (value * 10f).roundToInt()
    val whole = scaled / 10
    val frac = abs(scaled % 10)
    return "$whole.$frac"
}

private fun formatTwoDecimals(value: Float): String {
    val scaled = (value * 100f).roundToInt()
    val sign = if (scaled < 0) "-" else ""
    val absScaled = abs(scaled)
    val whole = absScaled / 100
    val frac = absScaled % 100
    val fracStr = if (frac < 10) "0$frac" else "$frac"
    return "$sign$whole.$fracStr"
}