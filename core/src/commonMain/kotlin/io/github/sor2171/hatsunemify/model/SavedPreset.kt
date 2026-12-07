package io.github.sor2171.hatsunemify.model

data class SavedPreset(
    val id: String,
    val preset: Preset,
)

data class PresetHeader(
    val id: String,
    val name: String,
    val width: Int,
    val height: Int,
)
