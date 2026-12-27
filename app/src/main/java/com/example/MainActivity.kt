package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.character.GarmentStyleSpec
import com.example.core.gltf.SettingsCodec
import com.example.ui.CharacterViewModel
import com.example.ui.Strings
import com.example.ui.StudioTab
import com.example.ui.components.ColorPickerDialog
import com.example.ui.components.ContextualGarmentPanel
import com.example.ui.components.GarmentDetailSheet
import com.example.ui.components.SnapshotPreviewDialog
import com.example.ui.components.StudioBottomNavBar
import com.example.ui.components.StudioControlsPanel
import com.example.ui.components.StudioStylistSheet
import com.example.ui.components.ViewportPanel
import com.example.ui.theme.CharacterCreatorTheme
import com.example.ui.theme.LuxuryColors
import java.io.ByteArrayOutputStream

private enum class SheetDetent {
    COLLAPSED,
    HALF,
    EXPANDED
}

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
    var sheetDetent by remember { mutableStateOf(SheetDetent.HALF) }
    var snapshotTrigger by remember { mutableStateOf<(((Bitmap) -> Unit) -> Unit)?>(null) }
    var capturedSnapshot by remember { mutableStateOf<Bitmap?>(null) }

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
            containerColor = LuxuryColors.CardBg,
            titleContentColor = Color.White,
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
                    Text("OK", color = LuxuryColors.VioletBright)
                }
            },
            dismissButton = {
                TextButton(onClick = { showShareImportDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    val defaultLookName = "${Strings.t(uiState.lang, "defaultLookName")} ${uiState.savedCharacters.size + 1}"
    val triggerSnapshotPreview: () -> Unit = {
        snapshotTrigger?.invoke { bmp ->
            capturedSnapshot = bmp
        }
    }
    val triggerSaveLookWithThumbnail: () -> Unit = {
        val trigger = snapshotTrigger
        if (trigger != null) {
            trigger { bmp ->
                viewModel.saveCurrentCharacter(defaultLookName, bmp)
            }
        } else {
            viewModel.saveCurrentCharacter(defaultLookName, null)
        }
    }

    capturedSnapshot?.let { bmp ->
        SnapshotPreviewDialog(
            rawBitmap = bmp,
            lang = uiState.lang,
            sex = uiState.sex,
            stageMood = uiState.stageMood,
            defaultName = defaultLookName,
            onSaveToLocalGallery = { name, thumb ->
                viewModel.saveCurrentCharacter(name, thumb)
            },
            onDismiss = { capturedSnapshot = null }
        )
    }

    var detailColorPicker by remember { mutableStateOf<Triple<String, String, (String) -> Unit>?>(null) }
    detailColorPicker?.let { (title, hex, onApply) ->
        ColorPickerDialog(
            title = title,
            initialHex = hex,
            onColorChanged = onApply,
            onDismiss = { detailColorPicker = null }
        )
    }

    uiState.detailGarmentId?.let { detailId ->
        val detailItem = uiState.clothingCatalog?.items?.firstOrNull { it.id == detailId }
        if (detailItem != null) {
            GarmentDetailSheet(
                item = detailItem,
                uiState = uiState,
                onDismiss = viewModel::closeGarmentDetail,
                onWearItem = viewModel::wearItem,
                onRemoveItem = viewModel::removeOutfitItem,
                onSetFitMode = viewModel::setGarmentFitMode,
                onSetClothColor = viewModel::setClothColor,
                onSetMaterial = viewModel::setGarmentMaterial,
                onSetPattern = { id, pattern ->
                    val current = uiState.clothStyles[id] ?: detailItem.style ?: GarmentStyleSpec()
                    viewModel.setShirtStyle(id, current.copy(pattern = pattern))
                },
                onToggleSave = viewModel::toggleSavedGarment,
                onOpenColorPicker = { title, hex, onApply ->
                    detailColorPicker = Triple(title, hex, onApply)
                }
            )
        }
    }

    val wornLayers = remember(uiState.clothingCatalog, uiState.wornOutfit) {
        val byId = uiState.clothingCatalog?.items?.associateBy { it.id }.orEmpty()
        uiState.wornOutfit
            .mapNotNull { byId[it] }
            .filter { it.slot != "underwear" && it.slot != "bra" }
            .sortedByDescending { it.layer }
    }
    val selectedGarmentItem = remember(wornLayers, uiState.selectedGarmentId) {
        wornLayers.firstOrNull { it.id == uiState.selectedGarmentId }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(LuxuryColors.Obsidian)
    ) {
        val isWide = maxWidth >= 600.dp

        val controls: @Composable (Modifier, Boolean) -> Unit = { mod, showInlineTabs ->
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
                onSaveCurrentLook = triggerSaveLookWithThumbnail,
                onLoadSavedLook = viewModel::loadSavedCharacter,
                onDuplicateSavedLook = viewModel::duplicateSavedCharacter,
                onRenameSavedLook = viewModel::renameSavedCharacter,
                onDeleteSavedLook = viewModel::deleteSavedCharacter,
                onSelectCollection = viewModel::setCollectionGender,
                onSelectCatalogueCategory = viewModel::selectCatalogueCategory,
                onSearchQueryChange = viewModel::setSearchQuery,
                onSelectStyleFilter = viewModel::setStyleFilter,
                onSelectOccasionFilter = viewModel::setOccasionFilter,
                onSelectSeasonFilter = viewModel::setSeasonFilter,
                onSelectMaterialFilter = viewModel::setMaterialFilter,
                onToggleFitOnlyFilter = viewModel::setFitOnlyFilter,
                onToggleSavedOnly = viewModel::setShowSavedOnly,
                onClearFilters = viewModel::clearCatalogueFilters,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onApplyTemplate = viewModel::applyOutfitTemplate,
                onOpenGarmentDetail = viewModel::openGarmentDetail,
                onSetFitMode = viewModel::setGarmentFitMode,
                onSetAccessory = viewModel::setAccessory,
                onRemoveAccessory = viewModel::removeAccessory,
                onClearAllAccessories = viewModel::clearAllAccessories,
                onApplyColourHarmony = viewModel::applyColourHarmony,
                onSelectGarmentType = viewModel::selectGarmentType,
                onApplyGarmentCut = viewModel::applyGarmentCut,
                onToggleTreatment = viewModel::toggleStyleTreatment,
                onClearTreatments = viewModel::clearStyleTreatments,
                onApplyWash = viewModel::applyWashVariant,
                onSetTattoo = viewModel::setTattoo,
                onRemoveTattoo = viewModel::removeTattoo,
                onClearTattoos = viewModel::clearTattoos,
                onSetTurntableEnabled = viewModel::setTurntableEnabled,
                onSelectGarmentOnAvatar = viewModel::selectGarmentOnAvatar,
                modifier = mod,
                showInlineTabBar = showInlineTabs
            )
        }

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                ViewportPanel(
                    uiState = uiState,
                    scene = viewModel.scene,
                    onSelectCameraPreset = viewModel::setCameraPreset,
                    onSelectStageMood = viewModel::setStageMood,
                    onCaptureSnapshot = triggerSnapshotPreview,
                    onRegisterSnapshotCapture = { fn -> snapshotTrigger = fn },
                    onToggleLang = viewModel::toggleLang,
                    onReset = viewModel::resetAll,
                    onOpenStylistSheet = { viewModel.setShowStylistSheet(true) },
                    onSelectInteractionMode = viewModel::setInteractionMode,
                    onReleaseAllPins = { viewModel.releaseAllClothPins(null) },
                    onRestorePins = { viewModel.restoreClothPins(null) },
                    onRelaxCloth = { viewModel.relaxCloth(null) },
                    onTogglePause = viewModel::togglePause,
                    onJump = viewModel::triggerJump,
                    onToggleTurntable = viewModel::toggleTurntable,
                    onStatsTick = viewModel::syncRuntimeStats,
                    onGarmentPicked = viewModel::selectGarmentOnAvatar,
                    onSelectGarmentOnAvatar = viewModel::selectGarmentOnAvatar,
                    bottomOverlayPadding = 14.dp,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                if (selectedGarmentItem != null) {
                    BackHandler { viewModel.clearSelectedGarment() }
                    ContextualGarmentPanel(
                        item = selectedGarmentItem,
                        uiState = uiState,
                        wornLayers = wornLayers,
                        onSelectGarment = viewModel::selectGarmentOnAvatar,
                        onClose = viewModel::clearSelectedGarment,
                        onFocusCamera = viewModel::focusCameraOnGarment,
                        onRemoveItem = viewModel::removeOutfitItem,
                        onSetFitMode = viewModel::setGarmentFitMode,
                        onSetClothColor = viewModel::setClothColor,
                        onSetMaterial = viewModel::setGarmentMaterial,
                        onSetPattern = viewModel::setGarmentPattern,
                        onToggleTreatment = viewModel::toggleStyleTreatment,
                        onClearTreatments = viewModel::clearStyleTreatments,
                        onApplyCut = viewModel::applyGarmentCut,
                        onSetShoeSize = viewModel::setShoeSize,
                        onSetShoeWidth = viewModel::setShoeWidth,
                        onSetShoeSoleVariant = viewModel::setShoeSoleVariant,
                        onOpenColorPicker = { title, hex, onApply ->
                            detailColorPicker = Triple(title, hex, onApply)
                        },
                        modifier = Modifier
                            .width(400.dp)
                            .fillMaxHeight()
                            .background(LuxuryColors.SheetBg)
                            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars))
                    )
                } else {
                    controls(
                        Modifier
                            .width(400.dp)
                            .fillMaxHeight()
                            .background(LuxuryColors.SheetBg)
                            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars)),
                        true
                    )
                }
            }
        } else {
            val density = LocalDensity.current
            val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val navBarReserve = 64.dp + navBarInset
            val handleHeight = 48.dp
            val sheetOverlap = 24.dp

            val halfContentHeight = (maxHeight * 0.36f).coerceIn(220.dp, 350.dp)
            val expandedContentHeight = (maxHeight * 0.65f).coerceIn(380.dp, 620.dp)
            val maxContentHeight = (maxHeight - navBarReserve - handleHeight - 84.dp)
                .coerceAtLeast(halfContentHeight)
            val effectiveExpanded = minOf(expandedContentHeight, maxContentHeight)

            val targetBodyHeight = when (sheetDetent) {
                SheetDetent.COLLAPSED -> 0.dp
                SheetDetent.HALF -> halfContentHeight
                SheetDetent.EXPANDED -> effectiveExpanded
            }

            var isDragging by remember { mutableStateOf(false) }
            var dragBaseHeightPx by remember { mutableFloatStateOf(0f) }
            var dragAccumPx by remember { mutableFloatStateOf(0f) }

            val animatedBodyHeight by animateDpAsState(
                targetValue = targetBodyHeight,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "sheetBodyHeight"
            )

            val displayBodyHeight = if (isDragging) {
                val px = (dragBaseHeightPx - dragAccumPx)
                    .coerceIn(0f, with(density) { effectiveExpanded.toPx() })
                with(density) { px.toDp() }
            } else {
                animatedBodyHeight
            }

            // Keep GL viewport height fixed between HALF and EXPANDED to prevent EGL resize flicker.
            val targetViewportHeight = if (sheetDetent == SheetDetent.COLLAPSED) {
                (maxHeight - navBarReserve - handleHeight + sheetOverlap).coerceAtLeast(220.dp)
            } else {
                (maxHeight - navBarReserve - handleHeight - halfContentHeight + sheetOverlap).coerceAtLeast(220.dp)
            }
            val animatedViewportHeight by animateDpAsState(
                targetValue = targetViewportHeight,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "viewportHeight"
            )

            BackHandler(enabled = selectedGarmentItem != null) {
                viewModel.clearSelectedGarment()
            }
            BackHandler(enabled = selectedGarmentItem == null && sheetDetent == SheetDetent.EXPANDED) {
                sheetDetent = SheetDetent.HALF
            }

            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            val activeTabTitle = Strings.t(uiState.lang, tabLabelKey(uiState.activeTab))

            Box(modifier = Modifier.fillMaxSize()) {
                // Full-bleed 3D stage extending behind status bar / notch
                ViewportPanel(
                    uiState = uiState,
                    scene = viewModel.scene,
                    onSelectCameraPreset = viewModel::setCameraPreset,
                    onSelectStageMood = viewModel::setStageMood,
                    onCaptureSnapshot = triggerSnapshotPreview,
                    onRegisterSnapshotCapture = { fn -> snapshotTrigger = fn },
                    onToggleLang = viewModel::toggleLang,
                    onReset = viewModel::resetAll,
                    onOpenStylistSheet = { viewModel.setShowStylistSheet(true) },
                    onSelectInteractionMode = viewModel::setInteractionMode,
                    onReleaseAllPins = { viewModel.releaseAllClothPins(null) },
                    onRestorePins = { viewModel.restoreClothPins(null) },
                    onRelaxCloth = { viewModel.relaxCloth(null) },
                    onTogglePause = viewModel::togglePause,
                    onJump = viewModel::triggerJump,
                    onToggleTurntable = viewModel::toggleTurntable,
                    onStatsTick = viewModel::syncRuntimeStats,
                    onGarmentPicked = viewModel::selectGarmentOnAvatar,
                    onSelectGarmentOnAvatar = viewModel::selectGarmentOnAvatar,
                    bottomOverlayPadding = 32.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(animatedViewportHeight)
                )

                // Contextual panel replaces bottom sheet body when a worn garment is selected directly on the avatar
                if (selectedGarmentItem != null) {
                    val ctxMaxHeight = (this@BoxWithConstraints.maxHeight * 0.42f).coerceIn(260.dp, 400.dp)
                    ContextualGarmentPanel(
                        item = selectedGarmentItem,
                        uiState = uiState,
                        wornLayers = wornLayers,
                        onSelectGarment = viewModel::selectGarmentOnAvatar,
                        onClose = viewModel::clearSelectedGarment,
                        onFocusCamera = viewModel::focusCameraOnGarment,
                        onRemoveItem = viewModel::removeOutfitItem,
                        onSetFitMode = viewModel::setGarmentFitMode,
                        onSetClothColor = viewModel::setClothColor,
                        onSetMaterial = viewModel::setGarmentMaterial,
                        onSetPattern = viewModel::setGarmentPattern,
                        onToggleTreatment = viewModel::toggleStyleTreatment,
                        onClearTreatments = viewModel::clearStyleTreatments,
                        onApplyCut = viewModel::applyGarmentCut,
                        onSetShoeSize = viewModel::setShoeSize,
                        onSetShoeWidth = viewModel::setShoeWidth,
                        onSetShoeSoleVariant = viewModel::setShoeSoleVariant,
                        onOpenColorPicker = { title, hex, onApply ->
                            detailColorPicker = Triple(title, hex, onApply)
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(bottom = navBarReserve)
                            .height(ctxMaxHeight)
                            .shadow(elevation = 18.dp, shape = sheetShape, ambientColor = Color.Black, spotColor = Color.Black)
                    )
                } else {
                    // Draggable 3-detent rounded bottom sheet above the fixed thumb-zone nav bar
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(bottom = navBarReserve)
                            .height(handleHeight + displayBodyHeight)
                            .shadow(elevation = 18.dp, shape = sheetShape, ambientColor = Color.Black, spotColor = Color.Black)
                            .clip(sheetShape)
                            .background(LuxuryColors.SheetBg)
                            .border(1.dp, LuxuryColors.GlassStroke, sheetShape)
                    ) {
                    // 48dp drag handle header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(handleHeight)
                            .semantics {
                                contentDescription = "$activeTabTitle panel"
                            }
                            .pointerInput(effectiveExpanded, targetBodyHeight) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        isDragging = true
                                        dragBaseHeightPx = with(density) { targetBodyHeight.toPx() }
                                        dragAccumPx = 0f
                                    },
                                    onDragEnd = {
                                        val finalDp = with(density) {
                                            (dragBaseHeightPx - dragAccumPx)
                                                .coerceIn(0f, with(density) { effectiveExpanded.toPx() })
                                                .toDp()
                                        }
                                        val midLow = halfContentHeight * 0.45f
                                        val midHigh = (halfContentHeight + effectiveExpanded) * 0.52f
                                        sheetDetent = when {
                                            finalDp < midLow -> SheetDetent.COLLAPSED
                                            finalDp < midHigh -> SheetDetent.HALF
                                            else -> SheetDetent.EXPANDED
                                        }
                                        isDragging = false
                                        dragAccumPx = 0f
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                        dragAccumPx = 0f
                                    },
                                    onVerticalDrag = { _, dragAmount ->
                                        dragAccumPx += dragAmount
                                    }
                                )
                            }
                            .clickable {
                                sheetDetent = when (sheetDetent) {
                                    SheetDetent.HALF -> SheetDetent.EXPANDED
                                    SheetDetent.EXPANDED -> SheetDetent.COLLAPSED
                                    SheetDetent.COLLAPSED -> SheetDetent.HALF
                                }
                            }
                            .testTag("sheet_drag_handle")
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                                .width(40.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(LuxuryColors.HandleBar)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 10.dp, start = 18.dp, end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = activeTabTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Icon(
                                imageVector = if (sheetDetent == SheetDetent.COLLAPSED) {
                                    Icons.Rounded.KeyboardArrowUp
                                } else {
                                    Icons.Rounded.KeyboardArrowDown
                                },
                                contentDescription = if (sheetDetent == SheetDetent.COLLAPSED) "Expand" else "Resize",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Active tab controls inside sheet body
                    if (displayBodyHeight > 4.dp) {
                        controls(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            false
                        )
                    }
                    }
                }

                // Fixed thumb-zone bottom navigation bar showing all 6 tabs
                StudioBottomNavBar(
                    activeTab = uiState.activeTab,
                    lang = uiState.lang,
                    onSelectTab = { tab ->
                        viewModel.selectTab(tab)
                        if (sheetDetent == SheetDetent.COLLAPSED) {
                            sheetDetent = SheetDetent.HALF
                        }
                    },
                    applyNavBarInsets = true,
                    showTopDivider = true,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

private fun tabLabelKey(tab: StudioTab): String = when (tab) {
    StudioTab.BODY -> "tabBody"
    StudioTab.FACE -> "tabFace"
    StudioTab.LOOK -> "tabLook"
    StudioTab.CLOTHES -> "tabClothes"
    StudioTab.MOTION -> "tabMotion"
    StudioTab.EXPORT -> "tabExport"
}
