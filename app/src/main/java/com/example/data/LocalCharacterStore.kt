package com.example.data

import android.content.Context
import android.graphics.Bitmap
import com.example.core.character.AccessorySelection
import com.example.core.character.GarmentStyleSpec
import com.example.core.character.TattooSelection
import com.example.core.gltf.SettingsCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@Serializable
data class SavedCharacterMeta(
    val id: String,
    val name: String,
    val sex: String,
    val stageMoodId: String = "studio",
    val lookId: String? = null,
    val savedAtMillis: Long = 0L,
    val collection: String = if (sex == "female") "women" else "men",
    val fitModes: Map<String, String> = emptyMap(),
    val materialOverrides: Map<String, String> = emptyMap(),
    val styleTag: String? = null,
    val occasionTag: String? = null,
    val accessories: List<AccessorySelection> = emptyList(),
    val selectedCuts: Map<String, String> = emptyMap(),
    val selectedTreatments: Map<String, List<String>> = emptyMap(),
    val garmentStyles: Map<String, GarmentStyleSpec> = emptyMap(),
    val tattoos: List<TattooSelection> = emptyList()
)

class LocalCharacterStore(context: Context) {
    private val baseDir = File(context.filesDir, "saved_characters")
    private val indexFile = File(baseDir, "index.json")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun listAll(): List<SavedCharacterMeta> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val raw = indexFile.readText()
            json.decodeFromString<List<SavedCharacterMeta>>(raw)
                .sortedByDescending { it.savedAtMillis }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun save(
        name: String,
        sex: String,
        stageMoodId: String,
        lookId: String?,
        settingsJson: String,
        thumbnail: Bitmap?,
        collection: String = if (sex == "female") "women" else "men",
        fitModes: Map<String, String> = emptyMap(),
        materialOverrides: Map<String, String> = emptyMap(),
        styleTag: String? = null,
        occasionTag: String? = null,
        accessories: List<AccessorySelection> = emptyList(),
        selectedCuts: Map<String, String> = emptyMap(),
        selectedTreatments: Map<String, List<String>> = emptyMap(),
        garmentStyles: Map<String, GarmentStyleSpec> = emptyMap(),
        tattoos: List<TattooSelection> = emptyList()
    ): SavedCharacterMeta {
        ensureDir()
        val id = UUID.randomUUID().toString().replace("-", "").take(12)
        val cleanName = name.trim().ifBlank { "My Look" }.take(32)
        val meta = SavedCharacterMeta(
            id = id,
            name = cleanName,
            sex = sex,
            stageMoodId = stageMoodId,
            lookId = lookId,
            savedAtMillis = System.currentTimeMillis(),
            collection = collection,
            fitModes = fitModes,
            materialOverrides = materialOverrides,
            styleTag = styleTag,
            occasionTag = occasionTag,
            accessories = accessories,
            selectedCuts = selectedCuts,
            selectedTreatments = selectedTreatments,
            garmentStyles = garmentStyles,
            tattoos = tattoos
        )

        val dataFile = settingsFile(id)
        val dataTmp = File(baseDir, "${id}.json.tmp")
        dataTmp.writeText(settingsJson)
        if (!dataTmp.renameTo(dataFile)) {
            dataFile.writeText(settingsJson)
            dataTmp.delete()
        }

        if (thumbnail != null && !thumbnail.isRecycled) {
            val thumb = SnapshotHelper.scaleThumbnail(thumbnail, maxWidth = 256, maxHeight = 320)
            val thumbFile = thumbnailFile(id)
            val thumbTmp = File(baseDir, "${id}_thumb.png.tmp")
            FileOutputStream(thumbTmp).use { out ->
                thumb.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
            if (!thumbTmp.renameTo(thumbFile)) {
                thumbTmp.copyTo(thumbFile, overwrite = true)
                thumbTmp.delete()
            }
            if (thumb !== thumbnail) {
                thumb.recycle()
            }
        }

        val next = listOf(meta) + listAll().filterNot { it.id == id }
        writeIndex(next)
        return meta
    }

    @Synchronized
    fun rename(id: String, newName: String): List<SavedCharacterMeta> {
        val safeId = sanitizeId(id) ?: return listAll()
        val cleanName = newName.trim().ifBlank { return listAll() }.take(32)
        val next = listAll().map { if (it.id == safeId) it.copy(name = cleanName) else it }
        writeIndex(next)
        return next
    }

    @Synchronized
    fun duplicate(id: String, newName: String? = null): SavedCharacterMeta? {
        val safeId = sanitizeId(id) ?: return null
        val src = listAll().firstOrNull { it.id == safeId } ?: return null
        val srcSettings = loadSettingsJson(safeId) ?: return null
        val copyId = UUID.randomUUID().toString().replace("-", "").take(12)
        val copyName = (newName ?: "${src.name} Copy").trim().take(32)
        val copyMeta = src.copy(
            id = copyId,
            name = copyName,
            savedAtMillis = System.currentTimeMillis()
        )
        ensureDir()
        settingsFile(copyId).writeText(srcSettings)
        val srcThumb = thumbnailFile(safeId)
        if (srcThumb.exists()) {
            runCatching { srcThumb.copyTo(thumbnailFile(copyId), overwrite = true) }
        }
        writeIndex(listOf(copyMeta) + listAll())
        return copyMeta
    }

    @Synchronized
    fun loadSettingsJson(id: String): String? {
        val safeId = sanitizeId(id) ?: return null
        val file = settingsFile(safeId)
        return if (file.exists()) runCatching { file.readText() }.getOrNull() else null
    }

    @Synchronized
    fun delete(id: String) {
        val safeId = sanitizeId(id) ?: return
        settingsFile(safeId).delete()
        thumbnailFile(safeId).delete()
        val next = listAll().filterNot { it.id == safeId }
        writeIndex(next)
    }

    fun thumbnailFile(id: String): File {
        val safeId = sanitizeId(id) ?: "invalid"
        return File(baseDir, "${safeId}_thumb.png")
    }

    private fun settingsFile(id: String): File = File(baseDir, "${id}.json")

    private fun sanitizeId(raw: String): String? {
        val s = SettingsCodec.sanitizeName(raw)
        return s.takeIf { it.isNotBlank() && it == raw }
    }

    private fun ensureDir() {
        if (!baseDir.exists()) baseDir.mkdirs()
    }

    private fun writeIndex(items: List<SavedCharacterMeta>) {
        ensureDir()
        val encoded = json.encodeToString(items)
        val tmp = File(baseDir, "index.json.tmp")
        tmp.writeText(encoded)
        if (!tmp.renameTo(indexFile)) {
            indexFile.writeText(encoded)
            tmp.delete()
        }
    }
}
