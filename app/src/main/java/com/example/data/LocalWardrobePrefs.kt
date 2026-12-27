package com.example.data

import android.content.Context
import com.example.core.character.AccessorySelection
import com.example.core.character.CollectionGender
import com.example.core.character.TattooSelection
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class WardrobePrefsData(
    val savedGarmentIds: Set<String> = emptySet(),
    val recentlyViewedIds: List<String> = emptyList(),
    val collectionGender: String = CollectionGender.MEN.id,
    val accessories: List<AccessorySelection> = emptyList(),
    val tattoos: List<TattooSelection> = emptyList()
)

class LocalWardrobePrefs(context: Context) {
    private val prefsFile = File(context.filesDir, "wardrobe_prefs.json")
    private val tmpFile = File(context.filesDir, "wardrobe_prefs.json.tmp")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    @Synchronized
    fun load(): WardrobePrefsData {
        if (!prefsFile.exists()) return WardrobePrefsData()
        return runCatching {
            json.decodeFromString<WardrobePrefsData>(prefsFile.readText())
        }.getOrDefault(WardrobePrefsData())
    }

    @Synchronized
    fun save(data: WardrobePrefsData) {
        runCatching {
            val encoded = json.encodeToString(data)
            tmpFile.writeText(encoded)
            if (!tmpFile.renameTo(prefsFile)) {
                prefsFile.writeText(encoded)
                tmpFile.delete()
            }
        }
    }
}
