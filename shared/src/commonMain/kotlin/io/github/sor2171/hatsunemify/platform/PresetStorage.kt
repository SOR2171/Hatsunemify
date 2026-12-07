package io.github.sor2171.hatsunemify.platform

import androidx.compose.runtime.Composable
import io.github.sor2171.hatsunemify.model.SavedPreset

data class PresetSummary(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean,
)

interface PresetStorage {
    suspend fun listCustomPresets(): List<PresetSummary>
    suspend fun loadCustomPreset(id: String): SavedPreset?
    suspend fun saveCustomPreset(saved: SavedPreset)
    suspend fun deleteCustomPreset(id: String)
}

@Composable
expect fun rememberPresetStorage(): PresetStorage
