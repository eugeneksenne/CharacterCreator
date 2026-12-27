package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.animation.Animator
import com.example.core.animation.Clips
import com.example.core.character.AccessorySelection
import com.example.core.character.AccessorySlot
import com.example.core.character.CatalogueCategory
import com.example.core.character.CharacterModel
import com.example.core.character.CollectionGender
import com.example.core.character.ColourHarmonyPalette
import com.example.core.character.FabricMaterial
import com.example.core.character.FashionOccasion
import com.example.core.character.FashionSeason
import com.example.core.character.GarmentCutDef
import com.example.core.character.GarmentFitMode
import com.example.core.character.GarmentStyleFamily
import com.example.core.character.GarmentTypeDef
import com.example.core.character.HairStyleSpec
import com.example.core.character.OutfitTemplate
import com.example.core.character.TattooSelection
import com.example.core.character.TattooZone
import com.example.core.character.WashVariantDef
import com.example.core.gltf.ExportOptions
import com.example.ui.CharacterUiState
import com.example.ui.CuratedLook
import com.example.ui.Strings
import com.example.ui.StudioTab
import com.example.ui.WardrobeCategory
import com.example.ui.theme.LuxuryColors
import com.example.ui.theme.MonoFont
import java.util.Locale

private data class ActiveColorEdit(
    val title: String,
    val initialHex: String,
    val onApply: (String) -> Unit
)

@Composable
fun StudioControlsPanel(
    uiState: CharacterUiState,
    onSelectTab: (StudioTab) -> Unit,
    onSelectCategory: (WardrobeCategory) -> Unit,
    onSelectCutFilter: (String) -> Unit,
    onFocusGarment: (String) -> Unit,
    onApplyCuratedLook: (CuratedLook) -> Unit,
    onOpenStylistSheet: () -> Unit,
    onSelectCameraPreset: (String) -> Unit,
    onSetSex: (String) -> Unit,
    onSetSlider: (String, Float) -> Unit,
    onSetColor: (String, String) -> Unit,
    onSetHair: (String?) -> Unit,
    onSelectHairFilter: (String) -> Unit,
    onSetHairStyle: (String, HairStyleSpec) -> Unit,
    onResetHairStyle: (String) -> Unit,
    onSetHairCollide: (Boolean) -> Unit,
    onSetBlink: (Boolean) -> Unit,
    onSetLookMode: (String) -> Unit,
    onSetBreastPhysics: (Boolean) -> Unit,
    onWearItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onSetClothColor: (String, String?, String?) -> Unit,
    onPlayClip: (String?) -> Unit,
    onTogglePause: () -> Unit,
    onJump: () -> Unit,
    onSetAnimSpeed: (Float) -> Unit,
    onSetIdleVary: (Boolean) -> Unit,
    onUpdateExportOptions: ((ExportOptions) -> ExportOptions) -> Unit,
    onExportGlb: () -> Unit,
    onSaveJson: () -> Unit,
    onLoadSettingsFile: () -> Unit,
    onShareCode: () -> Unit,
    onOpenLoadCodeDialog: () -> Unit,
    onSaveCurrentLook: () -> Unit,
    onLoadSavedLook: (String) -> Unit,
    onDuplicateSavedLook: (String) -> Unit,
    onRenameSavedLook: (String, String) -> Unit,
    onDeleteSavedLook: (String) -> Unit,
    onSelectCollection: (CollectionGender) -> Unit,
    onSelectCatalogueCategory: (CatalogueCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectStyleFilter: (GarmentStyleFamily?) -> Unit,
    onSelectOccasionFilter: (FashionOccasion?) -> Unit,
    onSelectSeasonFilter: (FashionSeason?) -> Unit,
    onSelectMaterialFilter: (FabricMaterial?) -> Unit,
    onToggleFitOnlyFilter: (Boolean) -> Unit,
    onToggleSavedOnly: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onApplyTemplate: (OutfitTemplate) -> Unit,
    onOpenGarmentDetail: (String) -> Unit,
    onSetFitMode: (String, GarmentFitMode) -> Unit,
    onSetAccessory: (AccessorySelection) -> Unit,
    onRemoveAccessory: (AccessorySlot) -> Unit,
    onClearAllAccessories: () -> Unit,
    onApplyColourHarmony: (ColourHarmonyPalette) -> Unit,
    onSelectGarmentType: (String) -> Unit,
    onApplyGarmentCut: (GarmentTypeDef, GarmentCutDef) -> Unit,
    onToggleTreatment: (String, String) -> Unit,
    onClearTreatments: (String) -> Unit,
    onApplyWash: (String, WashVariantDef) -> Unit,
    onSetTattoo: (TattooSelection) -> Unit,
    onRemoveTattoo: (TattooZone) -> Unit,
    onClearTattoos: () -> Unit,
    onSetTurntableEnabled: (Boolean) -> Unit,
    onSelectGarmentOnAvatar: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    showInlineTabBar: Boolean = true
) {
    val lang = uiState.lang
    var activeColorEdit by remember { mutableStateOf<ActiveColorEdit?>(null) }

    activeColorEdit?.let { edit ->
        ColorPickerDialog(
            title = edit.title,
            initialHex = edit.initialHex,
            onColorChanged = edit.onApply,
            onDismiss = { activeColorEdit = null }
        )
    }

    Surface(
        color = LuxuryColors.SheetBg,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (showInlineTabBar) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(LuxuryColors.SubtleDivider)
                )
                StudioBottomNavBar(
                    activeTab = uiState.activeTab,
                    lang = lang,
                    onSelectTab = onSelectTab,
                    applyNavBarInsets = false,
                    showTopDivider = false
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(LuxuryColors.SubtleDivider)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp)
                    .padding(top = 8.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (uiState.activeTab) {
                    StudioTab.BODY -> BodyTabContent(
                        uiState = uiState,
                        onSetSex = onSetSex,
                        onSetSlider = onSetSlider,
                        onSetBreastPhysics = onSetBreastPhysics
                    )

                    StudioTab.FACE -> FaceTabContent(
                        uiState = uiState,
                        onSelectCameraPreset = onSelectCameraPreset,
                        onSetSlider = onSetSlider
                    )

                    StudioTab.LOOK -> LookTabContent(
                        uiState = uiState,
                        onOpenColorPicker = { title, hex, onApply ->
                            activeColorEdit = ActiveColorEdit(title, hex, onApply)
                        },
                        onSetColor = onSetColor,
                        onSetHair = onSetHair,
                        onSelectHairFilter = onSelectHairFilter,
                        onSetHairStyle = onSetHairStyle,
                        onResetHairStyle = onResetHairStyle,
                        onSetHairCollide = onSetHairCollide,
                        onSetBlink = onSetBlink,
                        onSetLookMode = onSetLookMode,
                        onSetTattoo = onSetTattoo,
                        onRemoveTattoo = onRemoveTattoo,
                        onClearTattoos = onClearTattoos,
                        onFocusCameraPreset = onSelectCameraPreset
                    )

                    StudioTab.CLOTHES -> ClothesTabContent(
                        uiState = uiState,
                        onSelectCollection = onSelectCollection,
                        onSelectCatalogueCategory = onSelectCatalogueCategory,
                        onSearchQueryChange = onSearchQueryChange,
                        onSelectStyleFilter = onSelectStyleFilter,
                        onSelectOccasionFilter = onSelectOccasionFilter,
                        onSelectSeasonFilter = onSelectSeasonFilter,
                        onSelectMaterialFilter = onSelectMaterialFilter,
                        onToggleFitOnlyFilter = onToggleFitOnlyFilter,
                        onToggleSavedOnly = onToggleSavedOnly,
                        onClearFilters = onClearFilters,
                        onUndo = onUndo,
                        onRedo = onRedo,
                        onApplyTemplate = onApplyTemplate,
                        onOpenGarmentDetail = onOpenGarmentDetail,
                        onWearItem = onWearItem,
                        onSetFitMode = onSetFitMode,
                        onSetClothColor = onSetClothColor,
                        onFocusGarment = onFocusGarment,
                        onOpenStylistSheet = onOpenStylistSheet,
                        onSelectHairFilter = onSelectHairFilter,
                        onSetHair = onSetHair,
                        onSetHairStyle = onSetHairStyle,
                        onResetHairStyle = onResetHairStyle,
                        onSetAccessory = onSetAccessory,
                        onRemoveAccessory = onRemoveAccessory,
                        onClearAllAccessories = onClearAllAccessories,
                        onApplyColourHarmony = onApplyColourHarmony,
                        onSelectGarmentType = onSelectGarmentType,
                        onApplyGarmentCut = onApplyGarmentCut,
                        onToggleTreatment = onToggleTreatment,
                        onClearTreatments = onClearTreatments,
                        onApplyWash = onApplyWash,
                        onSelectGarmentOnAvatar = onSelectGarmentOnAvatar,
                        onOpenColorPicker = { title, hex, onApply ->
                            activeColorEdit = ActiveColorEdit(title, hex, onApply)
                        }
                    )

                    StudioTab.MOTION -> MotionTabContent(
                        uiState = uiState,
                        onPlayClip = onPlayClip,
                        onTogglePause = onTogglePause,
                        onJump = onJump,
                        onSetAnimSpeed = onSetAnimSpeed,
                        onSetIdleVary = onSetIdleVary,
                        onSetTurntableEnabled = onSetTurntableEnabled
                    )

                    StudioTab.EXPORT -> ExportTabContent(
                        uiState = uiState,
                        onSaveCurrentLook = onSaveCurrentLook,
                        onLoadSavedLook = onLoadSavedLook,
                        onDuplicateSavedLook = onDuplicateSavedLook,
                        onRenameSavedLook = onRenameSavedLook,
                        onDeleteSavedLook = onDeleteSavedLook,
                        onUpdateExportOptions = onUpdateExportOptions,
                        onExportGlb = onExportGlb,
                        onSaveJson = onSaveJson,
                        onLoadSettingsFile = onLoadSettingsFile,
                        onShareCode = onShareCode,
                        onOpenLoadCodeDialog = onOpenLoadCodeDialog
                    )
                }
            }
        }
    }
}

@Composable
fun StudioBottomNavBar(
    activeTab: StudioTab,
    lang: String,
    onSelectTab: (StudioTab) -> Unit,
    modifier: Modifier = Modifier,
    applyNavBarInsets: Boolean = true,
    showTopDivider: Boolean = true
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LuxuryColors.Obsidian.copy(alpha = 0.96f))
            .then(
                if (applyNavBarInsets) Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                else Modifier
            )
    ) {
        if (showTopDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(LuxuryColors.SubtleDivider)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val (labelKey, filledIcon, outlinedIcon) = tabMeta(tab)
                val pillBg by animateColorAsState(
                    targetValue = if (selected) LuxuryColors.VioletStart.copy(alpha = 0.30f) else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "navPillBg"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) LuxuryColors.VioletBright else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "navIconTint"
                )
                val labelColor by animateColorAsState(
                    targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "navLabelColor"
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                        .testTag("tab_${tab.name.lowercase()}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(46.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(pillBg)
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        0.75.dp,
                                        LuxuryColors.VioletBright.copy(alpha = 0.45f),
                                        RoundedCornerShape(999.dp)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Icon(
                            imageVector = if (selected) filledIcon else outlinedIcon,
                            contentDescription = Strings.t(lang, labelKey),
                            tint = iconTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = Strings.t(lang, labelKey),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private data class TabMeta(
    val labelKey: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private fun tabMeta(tab: StudioTab): TabMeta = when (tab) {
    StudioTab.BODY -> TabMeta("tabBody", Icons.Rounded.AccessibilityNew, Icons.Outlined.AccessibilityNew)
    StudioTab.FACE -> TabMeta("tabFace", Icons.Rounded.Face, Icons.Outlined.Face)
    StudioTab.LOOK -> TabMeta("tabLook", Icons.Rounded.Palette, Icons.Outlined.Palette)
    StudioTab.CLOTHES -> TabMeta("tabClothes", Icons.Rounded.Checkroom, Icons.Outlined.Checkroom)
    StudioTab.MOTION -> TabMeta("tabMotion", Icons.Rounded.DirectionsRun, Icons.Outlined.DirectionsRun)
    StudioTab.EXPORT -> TabMeta("tabExport", Icons.Rounded.FileUpload, Icons.Outlined.FileUpload)
}

@Composable
private fun BodyTabContent(
    uiState: CharacterUiState,
    onSetSex: (String) -> Unit,
    onSetSlider: (String, Float) -> Unit,
    onSetBreastPhysics: (Boolean) -> Unit
) {
    val lang = uiState.lang

    StudioSectionCard(
        title = Strings.t(lang, "sex"),
        icon = Icons.Rounded.AccessibilityNew
    ) {
        StudioSegmentedPill(
            options = listOf(
                "male" to Strings.t(lang, "sexMale"),
                "female" to Strings.t(lang, "sexFemale")
            ),
            selectedKey = uiState.sex,
            onSelect = onSetSex,
            tagPrefix = "sex"
        )
    }

    StudioSectionCard {
        for (s in CharacterModel.BODY_SLIDERS) {
            StudioSliderRow(
                label = Strings.t(lang, s.id),
                value = uiState.values[s.id] ?: s.default,
                tag = "slider_${s.id}",
                onValueChange = { onSetSlider(s.id, it) }
            )
        }
    }

    AnimatedVisibility(visible = uiState.sex == "female") {
        StudioSectionCard(title = Strings.t(lang, "secBreast")) {
            for (s in CharacterModel.BREAST_SLIDERS) {
                StudioSliderRow(
                    label = Strings.t(lang, s.id),
                    value = uiState.values[s.id] ?: s.default,
                    tag = "slider_${s.id}",
                    onValueChange = { onSetSlider(s.id, it) }
                )
            }
            StudioSwitchRow(
                label = Strings.t(lang, "breastPhysics"),
                checked = uiState.breastPhysics,
                tag = "switch_breast_physics",
                onCheckedChange = onSetBreastPhysics
            )
        }
    }
}

@Composable
private fun FaceTabContent(
    uiState: CharacterUiState,
    onSelectCameraPreset: (String) -> Unit,
    onSetSlider: (String, Float) -> Unit
) {
    val lang = uiState.lang

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = { onSelectCameraPreset("face") },
            colors = ButtonDefaults.buttonColors(
                containerColor = LuxuryColors.CardElevated,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .border(1.dp, LuxuryColors.SubtleDivider, RoundedCornerShape(14.dp))
                .testTag("focus_face_button")
        ) {
            Icon(
                Icons.Rounded.CenterFocusStrong,
                contentDescription = null,
                tint = LuxuryColors.VioletBright,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(Strings.t(lang, "cam_face"), maxLines = 1)
        }

        FilledTonalButton(
            onClick = { onSelectCameraPreset("face34") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("focus_face34_button")
        ) {
            Text(Strings.t(lang, "cam_face34"), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    StudioSectionCard(
        title = Strings.t(lang, "tabFace"),
        icon = Icons.Rounded.Face
    ) {
        for (s in CharacterModel.FACE_SLIDERS) {
            StudioSliderRow(
                label = Strings.t(lang, s.id),
                value = uiState.values[s.id] ?: s.default,
                tag = "slider_${s.id}",
                onValueChange = { onSetSlider(s.id, it) }
            )
        }
    }
}

@Composable
private fun LookTabContent(
    uiState: CharacterUiState,
    onOpenColorPicker: (String, String, (String) -> Unit) -> Unit,
    onSetColor: (String, String) -> Unit,
    onSetHair: (String?) -> Unit,
    onSelectHairFilter: (String) -> Unit,
    onSetHairStyle: (String, HairStyleSpec) -> Unit,
    onResetHairStyle: (String) -> Unit,
    onSetHairCollide: (Boolean) -> Unit,
    onSetBlink: (Boolean) -> Unit,
    onSetLookMode: (String) -> Unit,
    onSetTattoo: (TattooSelection) -> Unit,
    onRemoveTattoo: (TattooZone) -> Unit,
    onClearTattoos: () -> Unit,
    onFocusCameraPreset: (String) -> Unit
) {
    val lang = uiState.lang

    StudioSectionCard(
        title = Strings.t(lang, "colourTitle"),
        icon = Icons.Rounded.Palette
    ) {
        StudioColorRow(
            label = Strings.t(lang, "skin"),
            hex = uiState.skinColor,
            tag = "color_row_skin"
        ) {
            onOpenColorPicker(Strings.t(lang, "skin"), uiState.skinColor) { hex ->
                onSetColor("skin", hex)
            }
        }
        StudioColorRow(
            label = Strings.t(lang, "eyeColor"),
            hex = uiState.eyeColor,
            tag = "color_row_eyeColor"
        ) {
            onOpenColorPicker(Strings.t(lang, "eyeColor"), uiState.eyeColor) { hex ->
                onSetColor("eyeColor", hex)
            }
        }
        StudioColorRow(
            label = Strings.t(lang, "hairColor"),
            hex = uiState.hairColor,
            tag = "color_row_hairColor"
        ) {
            onOpenColorPicker(Strings.t(lang, "hairColor"), uiState.hairColor) { hex ->
                onSetColor("hairColor", hex)
            }
        }
        StudioColorRow(
            label = Strings.t(lang, "browColor"),
            hex = uiState.browColor,
            tag = "color_row_browColor"
        ) {
            onOpenColorPicker(Strings.t(lang, "browColor"), uiState.browColor) { hex ->
                onSetColor("browColor", hex)
            }
        }
    }

    StudioSectionCard {
        HairStudioSection(
            uiState = uiState,
            onSelectHairFilter = onSelectHairFilter,
            onSetHair = onSetHair,
            onSetHairStyle = onSetHairStyle,
            onResetHairStyle = onResetHairStyle
        )
    }

    TattoosSection(
        uiState = uiState,
        onSetTattoo = onSetTattoo,
        onRemoveTattoo = onRemoveTattoo,
        onClearTattoos = onClearTattoos,
        onFocusCameraPreset = onFocusCameraPreset
    )

    StudioSectionCard(
        title = Strings.t(lang, "look"),
        icon = Icons.Rounded.Visibility,
        iconTint = LuxuryColors.CoolMint
    ) {
        StudioSwitchRow(
            label = Strings.t(lang, "hairCollide"),
            checked = uiState.hairCollide,
            tag = "switch_hair_collide",
            onCheckedChange = onSetHairCollide
        )
        StudioSwitchRow(
            label = Strings.t(lang, "blink"),
            checked = uiState.blink,
            tag = "switch_blink",
            onCheckedChange = onSetBlink
        )
        StudioSegmentedPill(
            options = listOf(
                "off" to Strings.t(lang, "lookOff"),
                "camera" to Strings.t(lang, "lookCamera"),
                "touch" to Strings.t(lang, "lookTouch")
            ),
            selectedKey = uiState.lookMode,
            onSelect = onSetLookMode,
            tagPrefix = "look"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MotionTabContent(
    uiState: CharacterUiState,
    onPlayClip: (String?) -> Unit,
    onTogglePause: () -> Unit,
    onJump: () -> Unit,
    onSetAnimSpeed: (Float) -> Unit,
    onSetIdleVary: (Boolean) -> Unit,
    onSetTurntableEnabled: (Boolean) -> Unit
) {
    val lang = uiState.lang

    StudioSectionCard(
        title = Strings.t(lang, "fashionPosesTitle"),
        icon = Icons.Rounded.CenterFocusStrong
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (poseKey in Clips.FASHION_POSES) {
                TouchPillChip(
                    label = Strings.t(lang, "clip_$poseKey"),
                    selected = uiState.activeClip == poseKey,
                    onClick = { onPlayClip(poseKey) },
                    modifier = Modifier.testTag("clip_$poseKey")
                )
            }
        }

        StudioSwitchRow(
            label = Strings.t(lang, "turntableLabel"),
            checked = uiState.turntableEnabled,
            tag = "switch_turntable",
            onCheckedChange = onSetTurntableEnabled
        )
    }

    StudioSectionCard(
        title = Strings.t(lang, "anim"),
        icon = Icons.Rounded.DirectionsRun
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onTogglePause,
                enabled = uiState.activeClip != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LuxuryColors.VioletStart,
                    contentColor = LuxuryColors.OnAccent
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("anim_play_pause")
            ) {
                Icon(
                    imageVector = if (uiState.animPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(Strings.t(lang, if (uiState.animPaused) "play" else "pause"))
            }

            FilledTonalButton(
                onClick = onJump,
                enabled = uiState.isReady,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("anim_jump")
            ) {
                Text(Strings.t(lang, "jumpNow"))
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TouchPillChip(
                label = Strings.t(lang, "animNone"),
                selected = uiState.activeClip == null,
                onClick = { onPlayClip(null) },
                modifier = Modifier.testTag("clip_none")
            )
            for (clipKey in Clips.CLIPS.keys) {
                if (clipKey in Clips.FASHION_POSES) continue
                TouchPillChip(
                    label = Strings.t(lang, "clip_$clipKey"),
                    selected = uiState.activeClip == clipKey,
                    onClick = { onPlayClip(clipKey) },
                    modifier = Modifier.testTag("clip_$clipKey")
                )
            }
        }

        StudioSliderRow(
            label = Strings.t(lang, "speed"),
            value = uiState.animSpeed,
            valueRange = Animator.SPEED_MIN..Animator.SPEED_MAX,
            tag = "slider_anim_speed",
            format = { String.format(Locale.US, "%.2fx", it) },
            onValueChange = onSetAnimSpeed
        )

        StudioSwitchRow(
            label = Strings.t(lang, "idleVary"),
            checked = uiState.idleVary,
            tag = "switch_idle_vary",
            onCheckedChange = onSetIdleVary
        )
    }
}
