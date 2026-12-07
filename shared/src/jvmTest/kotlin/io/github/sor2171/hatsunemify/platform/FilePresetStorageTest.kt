package io.github.sor2171.hatsunemify.platform

import io.github.sor2171.hatsunemify.model.Preset
import io.github.sor2171.hatsunemify.model.SavedPreset
import io.github.sor2171.hatsunemify.model.UnprocessedPreset
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FilePresetStorageTest {

    @Test
    fun saveListLoadDeleteAndIgnoreCorruptFiles() = runBlocking {
        val tempDir = Files.createTempDirectory("hatsunemify_storage_test").toFile()
        try {
            val storage = FilePresetStorage(tempDir)
            assertEquals(emptyList(), storage.listCustomPresets())

            val saved = SavedPreset(
                id = "custom_1",
                preset = Preset(
                    inner = UnprocessedPreset(
                        name = "Test Miku",
                        width = 2,
                        height = 2,
                        sourceImg = ByteArray(12) { (it * 7).toByte() },
                    ),
                    assignments = intArrayOf(3, 2, 1, 0),
                ),
            )

            storage.saveCustomPreset(saved)
            File(tempDir, "corrupt.htsm").writeBytes(byteArrayOf(1, 2, 3, 4, 5))

            val listed = storage.listCustomPresets()
            assertEquals(1, listed.size)
            assertEquals("custom_1", listed[0].id)
            assertEquals("Test Miku", listed[0].name)
            assertEquals(false, listed[0].isBuiltIn)

            val loaded = storage.loadCustomPreset("custom_1")
            assertNotNull(loaded)
            assertEquals("Test Miku", loaded.preset.inner.name)
            assertContentEquals(saved.preset.inner.sourceImg, loaded.preset.inner.sourceImg)
            assertContentEquals(saved.preset.assignments, loaded.preset.assignments)

            storage.deleteCustomPreset("custom_1")
            assertNull(storage.loadCustomPreset("custom_1"))
            assertEquals(emptyList(), storage.listCustomPresets())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
