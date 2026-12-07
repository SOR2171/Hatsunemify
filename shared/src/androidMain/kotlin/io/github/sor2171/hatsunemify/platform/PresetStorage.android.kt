package io.github.sor2171.hatsunemify.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import io.github.sor2171.hatsunemify.model.PresetBinaryCodec
import io.github.sor2171.hatsunemify.model.SavedPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private class AndroidFilePresetStorage(
    private val directory: File,
) : PresetStorage {
    override suspend fun listCustomPresets(): List<PresetSummary> = withContext(Dispatchers.IO) {
        if (!directory.exists()) return@withContext emptyList()
        val files = directory.listFiles { file ->
            file.isFile && file.extension.equals("htsm", ignoreCase = true)
        } ?: return@withContext emptyList()
        files.sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                runCatching {
                    val header = PresetBinaryCodec.decodeHeader(file.readBytes())
                    PresetSummary(id = header.id, name = header.name, isBuiltIn = false)
                }.getOrNull()
            }
    }

    override suspend fun loadCustomPreset(id: String): SavedPreset? = withContext(Dispatchers.IO) {
        val file = fileForId(id)
        if (!file.isFile) return@withContext null
        runCatching {
            PresetBinaryCodec.decode(file.readBytes())
        }.getOrNull()
    }

    override suspend fun saveCustomPreset(saved: SavedPreset) {
        withContext(Dispatchers.IO) {
            if (!directory.exists()) {
                directory.mkdirs()
            }
            val encoded = PresetBinaryCodec.encode(saved)
            val target = fileForId(saved.id)
            val temp = File(directory, "${target.name}.tmp")
            temp.writeBytes(encoded)
            if (!temp.renameTo(target)) {
                target.writeBytes(encoded)
                temp.delete()
            }
        }
    }

    override suspend fun deleteCustomPreset(id: String) {
        withContext(Dispatchers.IO) {
            val file = fileForId(id)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private fun fileForId(id: String): File {
        val safe = id.replace(Regex("[^A-Za-z0-9._-]"), "_")
        require(safe.isNotBlank()) { "Preset id must not be blank" }
        return File(directory, "$safe.htsm")
    }
}

private object NoOpPresetStorage : PresetStorage {
    override suspend fun listCustomPresets(): List<PresetSummary> = emptyList()
    override suspend fun loadCustomPreset(id: String): SavedPreset? = null
    override suspend fun saveCustomPreset(saved: SavedPreset) = Unit
    override suspend fun deleteCustomPreset(id: String) = Unit
}

@Composable
actual fun rememberPresetStorage(): PresetStorage {
    if (LocalInspectionMode.current) {
        return remember { NoOpPresetStorage }
    }
    val filesDir = LocalContext.current.filesDir
    return remember(filesDir) {
        AndroidFilePresetStorage(File(filesDir, "presets"))
    }
}
