package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PanToolAlt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.South
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.simulation.ClothInteractionMode
import com.example.render.CharacterGlSurfaceView
import com.example.render.CharacterScene
import com.example.render.OrbitCamera
import com.example.render.StageMood
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.FindlytsColors
import com.example.ui.theme.LuxuryColors

@Composable
fun ViewportPanel(
    uiState: CharacterUiState,
    scene: CharacterScene,
    onSelectCameraPreset: (String) -> Unit,
    onSelectStageMood: (StageMood) -> Unit,
    onCaptureSnapshot: () -> Unit,
    onRegisterSnapshotCapture: (((Bitmap) -> Unit) -> Unit) -> Unit,
    onToggleLang: () -> Unit,
    onReset: () -> Unit,
    onOpenStylistSheet: () -> Unit,
    onSelectInteractionMode: (ClothInteractionMode) -> Unit,
    onReleaseAllPins: () -> Unit,
    onRestorePins: () -> Unit,
    onRelaxCloth: () -> Unit,
    onTogglePause: () -> Unit,
    onJump: () -> Unit,
    onToggleTurntable: () -> Unit,
    onStatsTick: () -> Unit,
    modifier: Modifier = Modifier,
    bottomOverlayPadding: Dp = 10.dp,
    onGarmentPicked: (String?) -> Unit = {},
    onSelectGarmentOnAvatar: (String?) -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val glViewHolder = remember { arrayOfNulls<CharacterGlSurfaceView>(1) }
    var hudFrameTick by remember { mutableLongStateOf(0L) }
    var showCameraStrip by remember { mutableStateOf(false) }
    var showLayersList by remember { mutableStateOf(false) }
    val showPinHud = uiState.interactionMode != ClothInteractionMode.ORBIT || uiState.hasDroppedGarment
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

    DisposableEffect(Unit) {
        onRegisterSnapshotCapture { callback ->
            glViewHolder[0]?.captureSnapshot(callback)
        }
        onDispose { }
    }

    LaunchedEffect(showPinHud) {
        if (showPinHud) {
            while (true) {
                withFrameNanos { ns ->
                    hudFrameTick = ns
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        var pausedOnce = false
        val observer = LifecycleEventObserver { _, event ->
            val v = glViewHolder[0] ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    pausedOnce = true
                    v.onPause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (pausedOnce) {
                        v.onResume()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BoxWithConstraints(
        modifier = modifier.background(LuxuryColors.Obsidian)
    ) {
        val isCompactWidth = maxWidth < 460.dp
        val showCenterTitle = maxWidth >= 420.dp

        AndroidView(
            factory = { ctx ->
                CharacterGlSurfaceView(
                    context = ctx,
                    scene = scene,
                    onStatsUpdate = onStatsTick,
                    onGarmentPicked = onGarmentPicked
                ).apply {
                    preserveEGLContextOnPause = true
                    glViewHolder[0] = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("gl_viewport")
        )

        if (showPinHud) {
            val vpMat = remember { FloatArray(16) }
            Canvas(modifier = Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION")
                hudFrameTick
                val markers = scene.lastPinMarkers
                if (markers.isNotEmpty()) {
                    scene.camera.copyVpMatrix(vpMat)
                    val w = size.width
                    val h = size.height
                    val showStructural = uiState.interactionMode == ClothInteractionMode.PIN
                    for (m in markers) {
                        if (!m.isUserPin && !showStructural) continue
                        val cx = vpMat[0] * m.x + vpMat[4] * m.y + vpMat[8] * m.z + vpMat[12]
                        val cy = vpMat[1] * m.x + vpMat[5] * m.y + vpMat[9] * m.z + vpMat[13]
                        val cw = vpMat[3] * m.x + vpMat[7] * m.y + vpMat[11] * m.z + vpMat[15]
                        if (cw <= 1e-3f) continue
                        val sx = ((cx / cw) * 0.5f + 0.5f) * w
                        val sy = (0.5f - (cy / cw) * 0.5f) * h
                        if (sx !in -20f..(w + 20f) || sy !in -20f..(h + 20f)) continue

                        val center = Offset(sx, sy)
                        if (m.isUserPin) {
                            drawCircle(
                                color = LuxuryColors.VioletBright.copy(alpha = 0.35f),
                                radius = 9.dp.toPx(),
                                center = center
                            )
                            drawCircle(
                                color = LuxuryColors.VioletBright,
                                radius = 5.dp.toPx(),
                                center = center,
                                style = Stroke(width = 1.8.dp.toPx())
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 3.2.dp.toPx(),
                                center = center
                            )
                        } else {
                            drawCircle(
                                color = LuxuryColors.CoolMint.copy(alpha = 0.78f),
                                radius = 3.2.dp.toPx(),
                                center = center
                            )
                            drawCircle(
                                color = Color.Black.copy(alpha = 0.45f),
                                radius = 3.2.dp.toPx(),
                                center = center,
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                    }
                }
            }
        }

        // Minimal full-bleed top scrim bar (notch & status-bar safe)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xC208090E), Color(0x5508090E), Color.Transparent)
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Reset + compact language toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onReset,
                        enabled = uiState.isReady && !uiState.isBusy,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(LuxuryColors.GlassBg)
                            .border(1.dp, LuxuryColors.GlassStroke, CircleShape)
                            .testTag("reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = Strings.t(uiState.lang, "reset"),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minWidth = 40.dp, minHeight = 36.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(LuxuryColors.GlassBg)
                            .border(1.dp, LuxuryColors.GlassStroke, RoundedCornerShape(999.dp))
                            .clickable(onClick = onToggleLang)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("lang_toggle")
                    ) {
                        Text(
                            text = uiState.lang.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                // Center: clean single-line studio title (hidden on ultra-narrow widths to keep HUD airy)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                ) {
                    if (showCenterTitle) {
                        Text(
                            text = Strings.t(uiState.lang, "buildMyLookTitle"),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.2).sp
                            ),
                            color = Color.White.copy(alpha = 0.94f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (uiState.isBusy) {
                        if (showCenterTitle) Spacer(Modifier.width(6.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = LuxuryColors.VioletBright
                        )
                    }
                }

                // Right: Snapshot shutter + Collapsible Camera/Stage drawer + Stylist Studio button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onToggleTurntable,
                        enabled = uiState.isReady,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (uiState.turntableEnabled) LuxuryColors.VioletStart.copy(alpha = 0.92f)
                                else LuxuryColors.GlassBg
                            )
                            .border(
                                1.dp,
                                if (uiState.turntableEnabled) LuxuryColors.VioletBright else LuxuryColors.GlassStroke,
                                CircleShape
                            )
                            .testTag("turntable_toggle_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RotateRight,
                            contentDescription = Strings.t(uiState.lang, "turntableLabel"),
                            tint = if (uiState.turntableEnabled) LuxuryColors.OnAccent else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onCaptureSnapshot,
                        enabled = uiState.isReady,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(LuxuryColors.GlassBg)
                            .border(1.dp, LuxuryColors.GlassStroke, CircleShape)
                            .testTag("snapshot_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = Strings.t(uiState.lang, "snapshotTitle"),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = { showCameraStrip = !showCameraStrip },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (showCameraStrip) LuxuryColors.VioletStart.copy(alpha = 0.92f)
                                else LuxuryColors.GlassBg
                            )
                            .border(
                                1.dp,
                                if (showCameraStrip) LuxuryColors.VioletBright else LuxuryColors.GlassStroke,
                                CircleShape
                            )
                            .testTag("toggle_camera_presets")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = Strings.t(uiState.lang, "cam_${uiState.activeCameraPreset}"),
                            tint = if (showCameraStrip) LuxuryColors.OnAccent else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box {
                        val hasCustomStudioState =
                            uiState.activeLookId != null ||
                                uiState.clothStyles.isNotEmpty() ||
                                uiState.clothPhysics.values.any { !it.isDefault() } ||
                                uiState.hasDroppedGarment
                        IconButton(
                            onClick = onOpenStylistSheet,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(LuxuryColors.GlassBg)
                                .border(
                                    1.dp,
                                    if (hasCustomStudioState) LuxuryColors.VioletBright else LuxuryColors.GlassStroke,
                                    CircleShape
                                )
                                .testTag("open_stylist_sheet_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = Strings.t(uiState.lang, "studioSheetTitle"),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (hasCustomStudioState) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(7.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(LuxuryColors.VioletBright)
                            )
                        }
                    }
                }
            }

            // Expandable camera presets + stage lighting moods drawer
            AnimatedVisibility(
                visible = showCameraStrip,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (preset in OrbitCamera.PRESETS) {
                            val selected = uiState.activeCameraPreset == preset
                            TouchPillChip(
                                label = Strings.t(uiState.lang, "cam_$preset"),
                                selected = selected,
                                onClick = { onSelectCameraPreset(preset) },
                                selectedColor = LuxuryColors.VioletStart.copy(alpha = 0.92f),
                                unselectedColor = LuxuryColors.GlassBgStrong,
                                modifier = Modifier.testTag("cam_$preset")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (mood in StageMood.entries) {
                            val selected = uiState.stageMood == mood
                            val accent = remember(mood.accentHex) {
                                runCatching { Color(android.graphics.Color.parseColor(mood.accentHex)) }
                                    .getOrDefault(LuxuryColors.VioletBright)
                            }
                            TouchPillChip(
                                label = Strings.t(uiState.lang, mood.labelKey),
                                selected = selected,
                                onClick = { onSelectStageMood(mood) },
                                selectedColor = accent.copy(alpha = 0.36f),
                                selectedBorder = accent,
                                unselectedColor = LuxuryColors.GlassBgStrong,
                                modifier = Modifier.testTag("mood_${mood.id}")
                            )
                        }
                    }
                }
            }

            // Status / error banner when busy or failed
            AnimatedVisibility(
                visible = uiState.statusMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val msg = uiState.statusMessage.orEmpty()
                Surface(
                    color = if (uiState.isError) MaterialTheme.colorScheme.error else LuxuryColors.GlassBgStrong,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .border(1.dp, LuxuryColors.GlassStroke, RoundedCornerShape(12.dp))
                        .testTag("viewport_status_banner")
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.isError) MaterialTheme.colorScheme.onError else Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            // Floating Worn Layers pill + selected garment pill / quiet tap-to-customise hint
            if (wornLayers.isNotEmpty() && uiState.interactionMode == ClothInteractionMode.ORBIT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TouchPillChip(
                        label = "${Strings.t(uiState.lang, "wornLayersBtn")} (${wornLayers.size})",
                        icon = Icons.Rounded.Layers,
                        selected = showLayersList,
                        onClick = { showLayersList = !showLayersList },
                        selectedColor = FindlytsColors.Accent,
                        selectedBorder = FindlytsColors.Accent,
                        unselectedColor = LuxuryColors.GlassBgStrong,
                        modifier = Modifier.testTag("worn_layers_toggle_btn")
                    )

                    if (selectedGarmentItem != null) {
                        val selName = selectedGarmentItem.label[uiState.lang]
                            ?: selectedGarmentItem.label["en"]
                            ?: selectedGarmentItem.id
                        val selHex = uiState.clothColors[selectedGarmentItem.id]?.primary
                            ?: selectedGarmentItem.colors.primary
                        Surface(
                            color = LuxuryColors.GlassBgStrong,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .border(1.dp, FindlytsColors.StrokeActive.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                                .testTag("selected_garment_hud_chip")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColorOrDefault(selHex))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                                )
                                Text(
                                    text = selName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.defaultMinSize(minWidth = 0.dp)
                                )
                                IconButton(
                                    onClick = { onSelectGarmentOnAvatar(null) },
                                    modifier = Modifier.testTag("selected_garment_hud_clear")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = Strings.t(uiState.lang, "close"),
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    } else if (!showCameraStrip && !showLayersList && !isCompactWidth) {
                        Surface(
                            color = LuxuryColors.GlassBg,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.border(1.dp, LuxuryColors.GlassStroke, RoundedCornerShape(999.dp))
                        ) {
                            Text(
                                text = Strings.t(uiState.lang, "tapAvatarHint"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showLayersList,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        color = LuxuryColors.GlassBgStrong,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .border(1.dp, LuxuryColors.GlassStroke, RoundedCornerShape(14.dp))
                            .testTag("worn_layers_list")
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = Strings.t(uiState.lang, "wornLayersTitle"),
                                style = MaterialTheme.typography.labelSmall,
                                color = FindlytsColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            wornLayers.forEach { layerItem ->
                                val isActive = uiState.selectedGarmentId == layerItem.id
                                val lbl = layerItem.label[uiState.lang] ?: layerItem.label["en"] ?: layerItem.id
                                val hex = uiState.clothColors[layerItem.id]?.primary ?: layerItem.colors.primary
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .defaultMinSize(minHeight = 42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isActive) FindlytsColors.Accent.copy(alpha = 0.16f)
                                            else Color.Transparent
                                        )
                                        .clickable {
                                            onSelectGarmentOnAvatar(layerItem.id)
                                            showLayersList = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .testTag("layer_pick_${layerItem.id}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColorOrDefault(hex))
                                            .border(0.75.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${layerItem.slot.replaceFirstChar { it.uppercase() }} · L${layerItem.layer}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = FindlytsColors.TextSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom floating stage dock (unified Row so Playback & CLO controls never collide on phones)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp)
                .padding(bottom = bottomOverlayPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Contextual Steam / Drop / Re-pin pills above mode bar when sculpting cloth
            AnimatedVisibility(
                visible = uiState.interactionMode != ClothInteractionMode.ORBIT || uiState.hasDroppedGarment,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier.align(Alignment.End)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    if (uiState.interactionMode != ClothInteractionMode.ORBIT) {
                        Surface(
                            color = LuxuryColors.GlassBgStrong,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.border(1.dp, LuxuryColors.GlassStroke, RoundedCornerShape(999.dp))
                        ) {
                            Text(
                                text = Strings.t(
                                    uiState.lang,
                                    if (uiState.interactionMode == ClothInteractionMode.PIN) "pinHint" else "grabHint"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    TouchPillChip(
                        label = Strings.t(uiState.lang, "clothSteam"),
                        selected = false,
                        icon = Icons.Rounded.Air,
                        onClick = onRelaxCloth,
                        enabled = uiState.isReady && uiState.clothEnabled,
                        unselectedColor = LuxuryColors.GlassBgStrong,
                        modifier = Modifier.testTag("viewport_steam_btn")
                    )

                    if (!uiState.hasDroppedGarment) {
                        TouchPillChip(
                            label = Strings.t(uiState.lang, "clothDrop"),
                            selected = false,
                            icon = Icons.Rounded.South,
                            onClick = onReleaseAllPins,
                            enabled = uiState.isReady && uiState.clothEnabled,
                            unselectedColor = LuxuryColors.GlassBgStrong,
                            modifier = Modifier.testTag("viewport_drop_btn")
                        )
                    } else {
                        TouchPillChip(
                            label = Strings.t(uiState.lang, "clothRepin"),
                            selected = true,
                            icon = Icons.Rounded.PushPin,
                            onClick = onRestorePins,
                            enabled = uiState.isReady,
                            selectedColor = LuxuryColors.VioletStart.copy(alpha = 0.94f),
                            modifier = Modifier.testTag("viewport_repin_btn")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Playback pill on bottom-left (compact so it never crowds the cloth mode bar)
                if (uiState.activeClip != null) {
                    val clipKey = uiState.activeClip
                    Surface(
                        color = LuxuryColors.GlassBgStrong,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.border(1.dp, LuxuryColors.GlassStroke, RoundedCornerShape(999.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
                        ) {
                            IconButton(
                                onClick = onTogglePause,
                                modifier = Modifier.testTag("quick_play_pause")
                            ) {
                                Icon(
                                    imageVector = if (uiState.animPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = Strings.t(
                                        uiState.lang,
                                        if (uiState.animPaused) "play" else "pause"
                                    ),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (!isCompactWidth) {
                                Text(
                                    text = Strings.t(uiState.lang, "clip_$clipKey"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(LuxuryColors.VioletStart.copy(alpha = 0.28f))
                                    .border(1.dp, LuxuryColors.VioletBright.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                    .clickable(onClick = onJump)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("quick_jump")
                            ) {
                                Text(
                                    text = Strings.t(uiState.lang, "jumpNow"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                // CLO interaction mode segmented dock on bottom-right
                if (uiState.clothEnabled) {
                    Surface(
                        color = LuxuryColors.GlassBgStrong,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(1.dp, LuxuryColors.GlassStroke, RoundedCornerShape(999.dp))
                            .testTag("cloth_interaction_bar")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(3.dp)
                        ) {
                            val modes = listOf(
                                Triple(ClothInteractionMode.ORBIT, "modeOrbit", Icons.Rounded.RotateRight),
                                Triple(ClothInteractionMode.GRAB, "modeGrab", Icons.Rounded.PanToolAlt),
                                Triple(ClothInteractionMode.PIN, "modePin", Icons.Rounded.PushPin)
                            )
                            for ((mode, labelKey, icon) in modes) {
                                val selected = uiState.interactionMode == mode
                                val tag = "mode_${mode.name.lowercase()}"
                                val showLabel = selected || !isCompactWidth || uiState.activeClip == null
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .defaultMinSize(minWidth = 42.dp, minHeight = 38.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) LuxuryColors.VioletStart else Color.Transparent)
                                        .clickable { onSelectInteractionMode(mode) }
                                        .padding(horizontal = if (showLabel) 10.dp else 8.dp, vertical = 6.dp)
                                        .testTag(tag)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = Strings.t(uiState.lang, labelKey),
                                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    if (showLabel) {
                                        Text(
                                            text = Strings.t(uiState.lang, labelKey),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
