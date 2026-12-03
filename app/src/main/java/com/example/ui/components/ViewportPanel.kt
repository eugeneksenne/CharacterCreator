package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.PanToolAlt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.South
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.LuxuryColors

@Composable
fun ViewportPanel(
    uiState: CharacterUiState,
    scene: CharacterScene,
    onSelectCameraPreset: (String) -> Unit,
    onToggleLang: () -> Unit,
    onReset: () -> Unit,
    onOpenStylistSheet: () -> Unit,
    onSelectInteractionMode: (ClothInteractionMode) -> Unit,
    onReleaseAllPins: () -> Unit,
    onRestorePins: () -> Unit,
    onRelaxCloth: () -> Unit,
    onTogglePause: () -> Unit,
    onJump: () -> Unit,
    onStatsTick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val glViewHolder = remember { arrayOfNulls<CharacterGlSurfaceView>(1) }
    var hudFrameTick by remember { mutableLongStateOf(0L) }
    val showPinHud = uiState.interactionMode != ClothInteractionMode.ORBIT || uiState.hasDroppedGarment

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

    Box(
        modifier = modifier
            .background(LuxuryColors.Obsidian)
    ) {
        AndroidView(
            factory = { ctx ->
                CharacterGlSurfaceView(ctx, scene, onStatsTick).apply {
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

        // Editorial luxury top scrim bar: Reset (left) · Build My Look (center) · Lang + Tailor Sheet (right)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xE6090A0F), Color(0x99090A0F), Color.Transparent)
                    )
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Left circular Reset button + compact Lang toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onReset,
                            enabled = uiState.isReady && !uiState.isBusy,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(LuxuryColors.CardBg.copy(alpha = 0.78f))
                                .border(1.dp, LuxuryColors.HairlineBorder, CircleShape)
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
                            modifier = Modifier
                                .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(LuxuryColors.CardBg.copy(alpha = 0.72f))
                                .border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(999.dp))
                                .clickable(onClick = onToggleLang)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("lang_toggle"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = uiState.lang.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Centered editorial branding: Build My Look + Built-in Wardrobe tagline
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Checkroom,
                                contentDescription = null,
                                tint = LuxuryColors.VioletBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = Strings.t(uiState.lang, "buildMyLookTitle"),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.2).sp
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (uiState.isBusy) {
                                Spacer(Modifier.width(4.dp))
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = LuxuryColors.VioletBright
                                )
                            }
                        }
                        Text(
                            text = Strings.t(uiState.lang, "buildMyLookTagline"),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                letterSpacing = 1.6.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Right Tune icon button opening CLO Garment & Physics Studio Bottom Sheet
                    Box {
                        val hasCustomStudioState =
                            uiState.activeLookId != null ||
                                uiState.clothStyles.isNotEmpty() ||
                                uiState.clothPhysics.values.any { !it.isDefault() } ||
                                uiState.hasDroppedGarment
                        IconButton(
                            onClick = onOpenStylistSheet,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(LuxuryColors.CardBg.copy(alpha = 0.85f))
                                .border(
                                    1.dp,
                                    if (hasCustomStudioState) {
                                        LuxuryColors.VioletBright
                                    } else {
                                        LuxuryColors.HairlineBorder
                                    },
                                    CircleShape
                                )
                                .testTag("open_stylist_sheet_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = Strings.t(uiState.lang, "studioSheetTitle"),
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        if (hasCustomStudioState) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(LuxuryColors.VioletBright)
                            )
                        }
                    }
                }

                // Translucent camera preset pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (preset in OrbitCamera.PRESETS) {
                        val selected = uiState.activeCameraPreset == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (selected) LuxuryColors.VioletStart.copy(alpha = 0.9f)
                                    else LuxuryColors.CardBg.copy(alpha = 0.65f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .clickable { onSelectCameraPreset(preset) }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                                .testTag("cam_$preset")
                        ) {
                            Text(
                                text = Strings.t(uiState.lang, "cam_$preset"),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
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
                        color = if (uiState.isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            LuxuryColors.CardBg.copy(alpha = 0.9f)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(10.dp))
                            .testTag("viewport_status_banner")
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (uiState.isError) {
                                MaterialTheme.colorScheme.onError
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Bottom-right CLO 3D interaction mode dock (Orbit · Grab · Pin) + quick Steam / Drop / Re-pin pills
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
        ) {
            AnimatedVisibility(
                visible = uiState.interactionMode != ClothInteractionMode.ORBIT || uiState.hasDroppedGarment,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState.interactionMode != ClothInteractionMode.ORBIT) {
                        Surface(
                            color = LuxuryColors.CardBg.copy(alpha = 0.84f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(999.dp))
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(LuxuryColors.CardBg.copy(alpha = 0.9f))
                            .border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(999.dp))
                            .clickable(enabled = uiState.isReady && uiState.clothEnabled) { onRelaxCloth() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("viewport_steam_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Air,
                            contentDescription = null,
                            tint = LuxuryColors.CoolMint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = Strings.t(uiState.lang, "clothSteam"),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }

                    if (!uiState.hasDroppedGarment) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(LuxuryColors.CardBg.copy(alpha = 0.9f))
                                .border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(999.dp))
                                .clickable(enabled = uiState.isReady && uiState.clothEnabled) { onReleaseAllPins() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("viewport_drop_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.South,
                                contentDescription = null,
                                tint = LuxuryColors.VioletBright,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = Strings.t(uiState.lang, "clothDrop"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(LuxuryColors.VioletStart.copy(alpha = 0.92f))
                                .border(1.dp, LuxuryColors.VioletBright, RoundedCornerShape(999.dp))
                                .clickable(enabled = uiState.isReady) { onRestorePins() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("viewport_repin_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = Strings.t(uiState.lang, "clothRepin"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            if (uiState.clothEnabled) {
                Surface(
                    color = LuxuryColors.CardBg.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(999.dp))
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (selected) LuxuryColors.VioletStart else Color.Transparent
                                    )
                                    .clickable { onSelectInteractionMode(mode) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag(tag)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = Strings.t(uiState.lang, labelKey),
                                    tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = Strings.t(uiState.lang, labelKey),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom-left floating playback pill when an animation clip is active
        AnimatedVisibility(
            visible = uiState.activeClip != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            val clipKey = uiState.activeClip ?: "idle"
            Surface(
                color = LuxuryColors.CardBg.copy(alpha = 0.92f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(999.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    IconButton(
                        onClick = onTogglePause,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("quick_play_pause")
                    ) {
                        Icon(
                            imageVector = if (uiState.animPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = Strings.t(
                                uiState.lang,
                                if (uiState.animPaused) "play" else "pause"
                            ),
                            tint = Color.White
                        )
                    }
                    Text(
                        text = Strings.t(uiState.lang, "clip_$clipKey"),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                    FilledTonalButton(
                        onClick = onJump,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("quick_jump")
                    ) {
                        Text(
                            text = Strings.t(uiState.lang, "jumpNow"),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

