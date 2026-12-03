package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.gltf.SettingsCodec
import com.example.ui.CharacterViewModel
import com.example.ui.Strings
import com.example.ui.components.StudioControlsPanel
import com.example.ui.components.StudioStylistSheet
import com.example.ui.components.ViewportPanel
import com.example.ui.theme.CharacterCreatorTheme
import com.example.ui.theme.LuxuryColors
import java.io.ByteArrayOutputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            CharacterCreatorTheme {
                CharacterCreatorApp()
            }
        }
    }
}

@Composable
fun CharacterCreatorApp(viewModel: CharacterViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var pendingGlbBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingJsonString by remember { mutableStateOf<String?>(null) }
    var showShareImportDialog by remember { mutableStateOf(false) }
    var shareCodeInput by remember { mutableStateOf("") }

    val createGlbLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("model/gltf-binary")
    ) { uri ->
        val data = pendingGlbBytes
        pendingGlbBytes = null
        if (uri != null && data != null) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(data)
                out.flush()
            }
        }
    }

    val createJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val text = pendingJsonString
        pendingJsonString = null
        if (uri != null && text != null) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.encodeToByteArray())
                out.flush()
            }
        }
    }

    val openSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArrayOutputStream()
                input.copyTo(buf)
                buf.toByteArray()
            }
            if (bytes != null) {
                val path = uri.lastPathSegment ?: "settings.json"
                viewModel.importSettingsFromBytes(path, bytes)
            }
        }
    }

    if (showShareImportDialog) {
        AlertDialog(
            onDismissRequest = { showShareImportDialog = false },
            title = { Text(Strings.t(uiState.lang, "exPasteCode")) },
            text = {
                OutlinedTextField(
                    value = shareCodeInput,
                    onValueChange = { shareCodeInput = it },
                    label = { Text("character=...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.testTag("share_code_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.importShareCode(shareCodeInput)
                        shareCodeInput = ""
                        showShareImportDialog = false
                    },
                    modifier = Modifier.testTag("share_code_apply")
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShareImportDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val onExportGlb: () -> Unit = {
        viewModel.exportGlb { fileName, bytes ->
            pendingGlbBytes = bytes
            createGlbLauncher.launch(fileName)
        }
    }

    val onSaveJson: () -> Unit = {
        val jsonStr = viewModel.buildSettingsJson()
        pendingJsonString = jsonStr
        val name = SettingsCodec.sanitizeName("character_${uiState.sex}") + ".json"
        createJsonLauncher.launch(name)
    }

    val onLoadFile: () -> Unit = {
        openSettingsLauncher.launch(arrayOf("application/json", "model/gltf-binary", "*/*"))
    }

    val onShareCode: () -> Unit = {
        val code = viewModel.generateShareCode()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("CharacterCreator Share Code", code))
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "character=$code")
        }
        context.startActivity(Intent.createChooser(sendIntent, Strings.t(uiState.lang, "exShare")))
    }

    if (uiState.showStylistSheet) {
        StudioStylistSheet(
            uiState = uiState,
            onDismiss = { viewModel.setShowStylistSheet(false) },
            onApplyCuratedLook = viewModel::applyCuratedLook,
            onFocusGarment = viewModel::focusGarment,
            onWearItem = viewModel::wearItem,
            onSetUnderwear = viewModel::setUnderwear,
            onSetClothEnabled = viewModel::setClothEnabled,
            onSetWindStrength = viewModel::setWindStrength,
            onSetShirtStyle = viewModel::setShirtStyle,
            onApplyCutPreset = viewModel::applyCutPreset,
            onSetGarmentPhysics = viewModel::setGarmentPhysics,
            onReleaseAllPins = viewModel::releaseAllClothPins,
            onRestorePins = viewModel::restoreClothPins,
            onRelaxCloth = viewModel::relaxCloth,
            onResetClothDrape = viewModel::resetClothDrape
        )
    }

    Scaffold(
        containerColor = LuxuryColors.Obsidian,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 600.dp

            val controls: @Composable (Modifier) -> Unit = { mod ->
                StudioControlsPanel(
                    uiState = uiState,
                    onSelectTab = viewModel::selectTab,
                    onSelectCategory = viewModel::selectWardrobeCategory,
                    onSelectCutFilter = viewModel::selectCutFilter,
                    onFocusGarment = viewModel::focusGarment,
                    onApplyCuratedLook = viewModel::applyCuratedLook,
                    onOpenStylistSheet = { viewModel.setShowStylistSheet(true) },
                    onSelectCameraPreset = viewModel::setCameraPreset,
                    onSetSex = viewModel::setSex,
                    onSetSlider = viewModel::setSlider,
                    onSetColor = viewModel::setColor,
                    onSetHair = viewModel::setHair,
                    onSelectHairFilter = viewModel::selectHairFilter,
                    onSetHairStyle = viewModel::setHairStyle,
                    onResetHairStyle = viewModel::resetHairStyle,
                    onSetHairCollide = viewModel::setHairCollide,
                    onSetBlink = viewModel::setBlink,
                    onSetLookMode = viewModel::setLookMode,
                    onSetBreastPhysics = viewModel::setBreastPhysics,
                    onWearItem = viewModel::wearItem,
                    onRemoveItem = viewModel::removeOutfitItem,
                    onSetClothColor = viewModel::setClothColor,
                    onPlayClip = viewModel::playClip,
                    onTogglePause = viewModel::togglePause,
                    onJump = viewModel::triggerJump,
                    onSetAnimSpeed = viewModel::setAnimSpeed,
                    onSetIdleVary = viewModel::setIdleVary,
                    onUpdateExportOptions = viewModel::updateExportOptions,
                    onExportGlb = onExportGlb,
                    onSaveJson = onSaveJson,
                    onLoadSettingsFile = onLoadFile,
                    onShareCode = onShareCode,
                    onOpenLoadCodeDialog = { showShareImportDialog = true },
                    modifier = mod
                )
            }

            val viewport: @Composable (Modifier) -> Unit = { mod ->
                ViewportPanel(
                    uiState = uiState,
                    scene = viewModel.scene,
                    onSelectCameraPreset = viewModel::setCameraPreset,
                    onToggleLang = viewModel::toggleLang,
                    onReset = viewModel::resetAll,
                    onOpenStylistSheet = { viewModel.setShowStylistSheet(true) },
                    onSelectInteractionMode = viewModel::setInteractionMode,
                    onReleaseAllPins = { viewModel.releaseAllClothPins(null) },
                    onRestorePins = { viewModel.restoreClothPins(null) },
                    onRelaxCloth = { viewModel.relaxCloth(null) },
                    onTogglePause = viewModel::togglePause,
                    onJump = viewModel::triggerJump,
                    onStatsTick = viewModel::syncRuntimeStats,
                    modifier = mod
                )
            }

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    viewport(Modifier.weight(1f).fillMaxHeight())
                    controls(Modifier.width(390.dp).fillMaxHeight())
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    viewport(Modifier.fillMaxWidth().weight(0.49f))
                    controls(Modifier.fillMaxWidth().weight(0.51f))
                }
            }
        }
    }
}
