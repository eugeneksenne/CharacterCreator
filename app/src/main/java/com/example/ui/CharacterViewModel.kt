package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.character.CharacterModel
import com.example.core.character.ClothingCatalog
import com.example.core.character.ClothingColors
import com.example.core.character.HairStyle
import com.example.core.gltf.ExportOptions
import com.example.core.gltf.GlbPack
import com.example.core.gltf.SettingsCodec
import com.example.core.simulation.ClothGarmentStats
import com.example.render.AndroidAssetProvider
import com.example.render.AndroidTextureImageProcessor
import com.example.render.CharacterScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StudioTab { BODY, FACE, LOOK, CLOTHES, MOTION, EXPORT }

data class CharacterUiState(
    val isReady: Boolean = false,
    val isBusy: Boolean = true,
    val statusMessage: String? = "Loading model...",
    val isError: Boolean = false,
    val lang: String = "en",
    val activeTab: StudioTab = StudioTab.BODY,
    val activeCameraPreset: String = "front",
    val sex: String = "male",
    val values: Map<String, Float> = CharacterModel.defaultValues(),
    val skinColor: String = CharacterModel.DEFAULT_TINTS.getValue("skin"),
    val hairColor: String = CharacterModel.DEFAULT_TINTS.getValue("hairColor"),
    val browColor: String = CharacterModel.DEFAULT_TINTS.getValue("browColor"),
    val eyeColor: String = CharacterModel.DEFAULT_TINTS.getValue("eyeColor"),
    val currentHairId: String? = null,
    val hairStyles: List<HairStyle> = emptyList(),
    val hairCollide: Boolean = true,
    val blink: Boolean = true,
    val lookMode: String = "camera",
    val clothingCatalog: ClothingCatalog? = null,
    val wornOutfit: List<String> = emptyList(),
    val clothColors: Map<String, ClothingColors> = emptyMap(),
    val underwearEnabled: Boolean = true,
    val clothEnabled: Boolean = true,
    val windStrength: Float = 0f,
    val breastPhysics: Boolean = true,
    val clothStats: List<ClothGarmentStats> = emptyList(),
    val activeClip: String? = null,
    val animPaused: Boolean = false,
    val animOneShot: Boolean = false,
    val animSpeed: Float = 1f,
    val idleVary: Boolean = true,
    val exportOptions: ExportOptions = ExportOptions(),
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val exportStatus: String? = null,
    val shareCode: String? = null
)

class CharacterViewModel(application: Application) : AndroidViewModel(application) {
    private val assetProvider = AndroidAssetProvider(application.assets)
    private val textureProcessor = AndroidTextureImageProcessor()
    val scene = CharacterScene(assetProvider)

    private val _uiState = MutableStateFlow(CharacterUiState())
    val uiState: StateFlow<CharacterUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scene.initBase()
                scene.loadInitialHairAndOutfit()
                syncStateFromScene(status = null, isBusy = false, isError = false)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isError = true,
                        statusMessage = e.message ?: "Failed to load character assets"
                    )
                }
            }
        }
    }

    fun syncRuntimeStats() {
        if (!scene.ready) return
        val anim = scene.animatorState()
        val cStats = synchronized(scene.lock) { scene.clothRuntime?.stats().orEmpty() }
        val cur = _uiState.value
        if (anim?.clip != cur.activeClip || anim?.paused != cur.animPaused ||
            anim?.oneShot != cur.animOneShot || cStats != cur.clothStats
        ) {
            _uiState.update {
                it.copy(
                    activeClip = anim?.clip,
                    animPaused = anim?.paused == true,
                    animOneShot = anim?.oneShot == true,
                    clothStats = cStats
                )
            }
        }
    }

    private fun syncStateFromScene(
        status: String? = _uiState.value.statusMessage,
        isBusy: Boolean = _uiState.value.isBusy,
        isError: Boolean = false
    ) {
        val snap = synchronized(scene.lock) {
            val anim = scene.animator?.state()
            _uiState.value.copy(
                isReady = scene.ready,
                isBusy = isBusy,
                statusMessage = status,
                isError = isError,
                sex = CharacterModel.sexOf(scene.values),
                values = scene.values.toMap(),
                skinColor = scene.skinColor,
                hairColor = scene.hairColor,
                browColor = scene.browColor,
                eyeColor = scene.eyeColor,
                currentHairId = scene.currentHairId,
                hairStyles = scene.hairManifest?.styles.orEmpty(),
                hairCollide = scene.hairCollideEnabled,
                blink = scene.blinkEnabled,
                lookMode = scene.lookMode,
                clothingCatalog = scene.clothingCatalog,
                wornOutfit = scene.wornOutfit.toList(),
                clothColors = scene.clothColors.toMap(),
                underwearEnabled = scene.underwearEnabled,
                clothEnabled = scene.clothEnabled,
                windStrength = scene.windStrength,
                breastPhysics = scene.breastPhysicsEnabled,
                activeClip = anim?.clip,
                animPaused = anim?.paused == true,
                animOneShot = anim?.oneShot == true,
                animSpeed = anim?.speedScale ?: 1f,
                idleVary = scene.idleVaryEnabled
            )
        }
        _uiState.value = snap
    }

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleLang() {
        _uiState.update { it.copy(lang = if (it.lang == "en") "da" else "en") }
    }

    fun setCameraPreset(preset: String) {
        scene.applyCameraPreset(preset)
        _uiState.update { it.copy(activeCameraPreset = preset) }
    }

    fun setSex(sex: String) {
        viewModelScope.launch(Dispatchers.IO) {
            scene.setSex(sex)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun setSlider(id: String, value: Float) {
        scene.setSlider(id, value)
        _uiState.update { st ->
            st.copy(values = st.values.toMutableMap().apply { put(id, value) })
        }
    }

    fun setColor(key: String, hex: String) {
        scene.setColor(key, hex)
        _uiState.update {
            when (key) {
                "skin" -> it.copy(skinColor = hex)
                "hairColor" -> it.copy(hairColor = hex)
                "browColor" -> it.copy(browColor = hex)
                "eyeColor" -> it.copy(eyeColor = hex)
                else -> it
            }
        }
    }

    fun setHair(id: String?) {
        _uiState.update { it.copy(isBusy = true, statusMessage = Strings.t(it.lang, "hairLoading")) }
        viewModelScope.launch(Dispatchers.IO) {
            scene.setHair(id)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun setHairCollide(on: Boolean) {
        synchronized(scene.lock) { scene.hairCollideEnabled = on }
        _uiState.update { it.copy(hairCollide = on) }
    }

    fun setBlink(on: Boolean) {
        synchronized(scene.lock) { scene.blinkEnabled = on }
        _uiState.update { it.copy(blink = on) }
    }

    fun setLookMode(mode: String) {
        synchronized(scene.lock) { scene.lookMode = mode }
        _uiState.update { it.copy(lookMode = mode) }
    }

    fun setBreastPhysics(on: Boolean) {
        synchronized(scene.lock) { scene.breastPhysicsEnabled = on }
        _uiState.update { it.copy(breastPhysics = on) }
    }

    fun wearItem(id: String) {
        _uiState.update { it.copy(isBusy = true, statusMessage = Strings.t(it.lang, "clothLoading")) }
        viewModelScope.launch(Dispatchers.IO) {
            scene.wearItem(id)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun takeOffSlot(slot: String) {
        viewModelScope.launch(Dispatchers.IO) {
            scene.takeOffSlot(slot)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun setUnderwear(on: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            scene.setUnderwear(on)
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun setClothColor(id: String, primary: String? = null, secondary: String? = null) {
        scene.setClothColor(id, primary, secondary)
        syncStateFromScene()
    }

    fun setClothEnabled(on: Boolean) {
        synchronized(scene.lock) { scene.clothEnabled = on }
        _uiState.update { it.copy(clothEnabled = on) }
    }

    fun setWindStrength(w: Float) {
        synchronized(scene.lock) { scene.windStrength = w }
        _uiState.update { it.copy(windStrength = w) }
    }

    fun playClip(clip: String?) {
        scene.playClip(clip)
        syncRuntimeStats()
    }

    fun togglePause() {
        scene.togglePause()
        syncRuntimeStats()
    }

    fun triggerJump() {
        scene.triggerJump()
        syncRuntimeStats()
    }

    fun setAnimSpeed(speed: Float) {
        scene.setAnimSpeed(speed)
        _uiState.update { it.copy(animSpeed = speed) }
    }

    fun setIdleVary(on: Boolean) {
        synchronized(scene.lock) { scene.idleVaryEnabled = on }
        _uiState.update { it.copy(idleVary = on) }
    }

    fun resetAll() {
        _uiState.update { it.copy(isBusy = true, statusMessage = Strings.t(it.lang, "loading")) }
        viewModelScope.launch(Dispatchers.IO) {
            scene.resetAll()
            syncStateFromScene(status = null, isBusy = false)
        }
    }

    fun updateExportOptions(transform: (ExportOptions) -> ExportOptions) {
        _uiState.update { it.copy(exportOptions = transform(it.exportOptions)) }
    }

    fun generateShareCode(): String {
        val code = SettingsCodec.encodeSettingsParam(scene.currentSettings())
        _uiState.update { it.copy(shareCode = code, exportStatus = Strings.t(it.lang, "exCopied")) }
        return code
    }

    fun buildSettingsJson(): String = SettingsCodec.toJson(scene.currentSettings(), pretty = true)

    fun importSettingsFromBytes(fileName: String, bytes: ByteArray) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val settings = if (fileName.endsWith(".glb", ignoreCase = true)) {
                    val (json, _) = GlbPack.parseGlb(bytes)
                    val extras = json["extras"] ?: throw IllegalArgumentException("No extras in GLB")
                    val cc = SettingsCodec.settingsFromJsonElement(extras)
                    SettingsCodec.parseSettingsJson(cc.toString(), CharacterModel.SLIDER_IDS)
                } else {
                    SettingsCodec.parseSettingsJson(bytes.decodeToString(), CharacterModel.SLIDER_IDS)
                }
                scene.applySettings(settings)
                syncStateFromScene(status = null, isBusy = false)
                _uiState.update { it.copy(exportStatus = Strings.t(it.lang, "exLoaded")) }
            } catch (e: Exception) {
                _uiState.update { it.copy(exportStatus = e.message ?: "Failed to load settings") }
            }
        }
    }

    fun importShareCode(raw: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val settings = SettingsCodec.decodeSettingsParam(raw, CharacterModel.SLIDER_IDS)
                scene.applySettings(settings)
                syncStateFromScene(status = null, isBusy = false)
                _uiState.update { it.copy(exportStatus = Strings.t(it.lang, "exLoaded")) }
            } catch (e: Exception) {
                _uiState.update { it.copy(exportStatus = e.message ?: "Invalid share code") }
            }
        }
    }

    fun exportGlb(onResult: (String, ByteArray) -> Unit) {
        val opts = SettingsCodec.normalizeExportOptions(_uiState.value.exportOptions)
        _uiState.update {
            it.copy(
                isExporting = true,
                exportProgress = 0.02f,
                exportStatus = Strings.t(it.lang, "exBusy")
            )
        }
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val bytes = scene.exportGlb(opts, textureProcessor) { frac, msg ->
                    _uiState.update { it.copy(exportProgress = frac, exportStatus = msg) }
                }
                val fileName = SettingsCodec.exportFileName(_uiState.value.sex, opts)
                val sizeLabel = if (bytes.size > 1048576) {
                    String.format("%.1f MB", bytes.size / 1048576f)
                } else {
                    "${bytes.size / 1024} kB"
                }
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = 1f,
                        exportStatus = "${Strings.t(it.lang, "exDone")}: $fileName ($sizeLabel)"
                    )
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onResult(fileName, bytes)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportStatus = "Export failed: ${e.message ?: e}"
                    )
                }
            }
        }
    }
}
