package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.character.HairCatalogHelper
import com.example.core.character.HairStyleSpec
import com.example.ui.CharacterUiState
import com.example.ui.Strings
import com.example.ui.theme.LuxuryColors
import com.example.ui.theme.MonoFont
import java.util.Locale

@Composable
fun HairStudioSection(
    uiState: CharacterUiState,
    onSelectHairFilter: (String) -> Unit,
    onSetHair: (String?) -> Unit,
    onSetHairStyle: (String, HairStyleSpec) -> Unit,
    onResetHairStyle: (String) -> Unit
) {
    val lang = uiState.lang
    val hairTint = remember(uiState.hairColor) { parseHexColorOrDefault(uiState.hairColor) }
    val filteredStyles = remember(
        uiState.hairStyles,
        uiState.selectedHairFilter,
        uiState.sex,
        uiState.currentHairId
    ) {
        HairCatalogHelper.filterStyles(
            styles = uiState.hairStyles,
            filter = uiState.selectedHairFilter,
            sex = uiState.sex,
            currentHairId = uiState.currentHairId
        )
    }

    var sculptExpanded by remember { mutableStateOf(false) }
    val currentId = uiState.currentHairId
    val currentStyle = remember(uiState.hairStyles, currentId) {
        uiState.hairStyles.firstOrNull { it.id == currentId }
    }
    val currentSpec = if (currentId != null) {
        uiState.hairStyleSpecs[currentId]
            ?: currentStyle?.style
            ?: currentStyle?.variations?.firstOrNull()?.style
            ?: HairStyleSpec()
    } else {
        HairStyleSpec()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Strings.t(lang, "hairStudioTitle"),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White
            )
            Surface(
                color = LuxuryColors.CardElevated,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(999.dp))
            ) {
                Text(
                    text = "${filteredStyles.size} ${Strings.t(lang, "hairCutsBadge")}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFont,
                    color = LuxuryColors.VioletBright,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // Category filter pills (48dp min touch target)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (flt in HairCatalogHelper.HAIR_FILTERS) {
                val active = uiState.selectedHairFilter == flt
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) LuxuryColors.VioletStart else LuxuryColors.CardElevated)
                        .border(
                            1.dp,
                            if (active) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
                            RoundedCornerShape(999.dp)
                        )
                        .clickable { onSelectHairFilter(flt) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("hair_flt_$flt")
                ) {
                    Text(
                        text = Strings.t(lang, "hairFlt_$flt"),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        // Horizontal hairstyle cards
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hair_selector"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            item(key = "hair_none") {
                val selected = currentId == null
                HairStyleCard(
                    styleId = "none",
                    category = "none",
                    label = Strings.t(lang, "hairNone"),
                    sexBadge = null,
                    textureBadge = null,
                    hairColor = hairTint,
                    selected = selected,
                    onLabel = Strings.t(lang, "wearingBadge"),
                    onClick = { onSetHair(null) },
                    modifier = Modifier.testTag("hair_card_none")
                )
            }

            items(filteredStyles, key = { it.id }) { style ->
                val selected = currentId == style.id
                val lbl = style.label[lang] ?: style.label["en"] ?: style.id
                val badge = when (style.sex) {
                    "male" -> Strings.t(lang, "hairBadgeMale")
                    "female" -> Strings.t(lang, "hairBadgeFemale")
                    else -> null
                }
                val texType = (style.style?.textureType ?: style.variations.firstOrNull()?.style?.textureType ?: 1).coerceIn(1, 4)
                val texBadge = "T$texType"
                HairStyleCard(
                    styleId = style.id,
                    category = HairCatalogHelper.categoryOf(style),
                    label = lbl,
                    sexBadge = badge,
                    textureBadge = texBadge,
                    hairColor = hairTint,
                    selected = selected,
                    onLabel = Strings.t(lang, "wearingBadge"),
                    onClick = { onSetHair(style.id) },
                    modifier = Modifier.testTag("hair_card_${style.id}")
                )
            }
        }

        // Per-style Variations selector row
        val variations = currentStyle?.variations.orEmpty()
        AnimatedVisibility(visible = currentId != null && variations.isNotEmpty()) {
            val id = currentId ?: return@AnimatedVisibility
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = Strings.t(lang, "hairVariationsTitle"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (variant in variations) {
                        val active = currentSpec.variantId == variant.id
                        val vLabel = variant.label[lang] ?: variant.label["en"] ?: variant.id
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) LuxuryColors.VioletStart.copy(alpha = 0.88f)
                                    else LuxuryColors.CardElevated
                                )
                                .border(
                                    1.dp,
                                    if (active) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSetHairStyle(id, variant.style) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("hair_var_${variant.id}")
                        ) {
                            Text(
                                text = vLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Modular Fronts (Snap-on Bangs & Baby Hairs)
        AnimatedVisibility(visible = currentId != null) {
            val id = currentId ?: return@AnimatedVisibility
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = Strings.t(lang, "hairBangsTitle"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (bangOpt in HairCatalogHelper.BANGS_OPTIONS) {
                        val active = currentSpec.bangs == bangOpt
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (active) LuxuryColors.CoolMint.copy(alpha = 0.22f)
                                    else LuxuryColors.CardElevated
                                )
                                .border(
                                    1.dp,
                                    if (active) LuxuryColors.CoolMint else LuxuryColors.HairlineBorder,
                                    RoundedCornerShape(999.dp)
                                )
                                .clickable {
                                    onSetHairStyle(id, currentSpec.copy(bangs = bangOpt))
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("hair_bangs_$bangOpt")
                        ) {
                            Text(
                                text = Strings.t(lang, "bangs_$bangOpt"),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Expandable real-time Hair Sculpt & Realism sliders
        AnimatedVisibility(visible = currentId != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LuxuryColors.CardElevated)
                    .border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { sculptExpanded = !sculptExpanded }
                        .testTag("hair_sculpt_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = LuxuryColors.VioletBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = Strings.t(lang, "hairSculptTitle"),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                    Icon(
                        imageVector = if (sculptExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = Strings.t(lang, "hairSculptTitle"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = sculptExpanded && currentId != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val id = currentId ?: return@Column
                        HairSculptSlider(
                            label = Strings.t(lang, "hairLength"),
                            value = currentSpec.lengthScale,
                            range = -0.5f..0.8f,
                            tag = "slider_hair_length"
                        ) { v ->
                            onSetHairStyle(id, currentSpec.copy(lengthScale = v))
                        }
                        HairSculptSlider(
                            label = Strings.t(lang, "hairHairline"),
                            value = currentSpec.hairlineHeight,
                            range = -0.45f..0.45f,
                            tag = "slider_hair_hairline"
                        ) { v ->
                            onSetHairStyle(id, currentSpec.copy(hairlineHeight = v))
                        }
                        HairSculptSlider(
                            label = Strings.t(lang, "hairCrown"),
                            value = currentSpec.crownLift,
                            range = -0.35f..0.9f,
                            tag = "slider_hair_crown"
                        ) { v ->
                            onSetHairStyle(id, currentSpec.copy(crownLift = v))
                        }
                        HairSculptSlider(
                            label = Strings.t(lang, "hairTaper"),
                            value = currentSpec.sideTaper,
                            range = -0.5f..0.8f,
                            tag = "slider_hair_taper"
                        ) { v ->
                            onSetHairStyle(id, currentSpec.copy(sideTaper = v))
                        }
                        HairSculptSlider(
                            label = Strings.t(lang, "hairVolume"),
                            value = currentSpec.volumeScale,
                            range = -0.45f..0.75f,
                            tag = "slider_hair_volume"
                        ) { v ->
                            onSetHairStyle(id, currentSpec.copy(volumeScale = v))
                        }
                        HairSculptSlider(
                            label = Strings.t(lang, "hairWave"),
                            value = currentSpec.waveAmp,
                            range = 0f..0.95f,
                            tag = "slider_hair_wave"
                        ) { v ->
                            onSetHairStyle(id, currentSpec.copy(waveAmp = v))
                        }
                        HairSculptSlider(
                            label = Strings.t(lang, "hairShine"),
                            value = currentSpec.shine,
                            range = 0f..1f,
                            tag = "slider_hair_shine"
                        ) { v ->
                            onSetHairStyle(id, currentSpec.copy(shine = v))
                        }
                        HairSculptSlider(
                            label = Strings.t(lang, "hairScalpFade"),
                            value = currentSpec.scalpFade,
                            range = 0f..1f,
                            tag = "slider_hair_scalpfade"
                        ) { v ->
                            onSetHairStyle(id, currentSpec.copy(scalpFade = v))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { onResetHairStyle(id) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("hair_reset_sculpt")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(Strings.t(lang, "hairReset"))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HairSculptSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    tag: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = String.format(Locale.US, "%+.2f", value),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFont,
                color = LuxuryColors.VioletBright
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = LuxuryColors.VioletStart,
                inactiveTrackColor = LuxuryColors.HairlineBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        )
    }
}

@Composable
private fun HairStyleCard(
    styleId: String,
    category: String,
    label: String,
    sexBadge: String?,
    textureBadge: String?,
    hairColor: Color,
    selected: Boolean,
    onLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
        label = "hairCardBorder"
    )
    val bgBrush = if (selected) {
        Brush.verticalGradient(
            listOf(LuxuryColors.VioletStart.copy(alpha = 0.24f), LuxuryColors.CardElevated)
        )
    } else {
        Brush.verticalGradient(listOf(LuxuryColors.CardElevated, LuxuryColors.Obsidian))
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(96.dp)
            .defaultMinSize(minHeight = 108.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgBrush)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            contentAlignment = Alignment.Center
        ) {
            HairSilhouetteGlyph(
                styleId = styleId,
                category = category,
                hairColor = hairColor,
                modifier = Modifier.fillMaxSize()
            )
            if (textureBadge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(RoundedCornerShape(6.dp))
                        .background(LuxuryColors.Obsidian.copy(alpha = 0.85f))
                        .border(1.dp, LuxuryColors.HairlineBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = textureBadge,
                        fontSize = 8.sp,
                        fontFamily = MonoFont,
                        color = LuxuryColors.VioletBright
                    )
                }
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(999.dp))
                        .background(LuxuryColors.VioletStart)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = onLabel,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            } else if (sexBadge != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(LuxuryColors.Obsidian.copy(alpha = 0.85f))
                        .border(1.dp, LuxuryColors.HairlineBorder, CircleShape)
                ) {
                    Text(
                        text = sexBadge,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun HairSilhouetteGlyph(
    styleId: String,
    category: String,
    hairColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val headR = minOf(w, h) * 0.25f
        val headCy = h * 0.52f
        val headBrush = Color(0xFF3E4252)

        drawCircle(
            color = headBrush.copy(alpha = 0.42f),
            radius = headR,
            center = Offset(cx, headCy)
        )

        if (styleId == "none") {
            drawCircle(
                color = headBrush.copy(alpha = 0.85f),
                radius = headR * 0.96f,
                center = Offset(cx, headCy),
                style = Stroke(width = 2.dp.toPx())
            )
            return@Canvas
        }

        val id = styleId.lowercase()
        val fill = hairColor.copy(alpha = 0.94f)
        val highlight = Color.White.copy(alpha = 0.16f)

        when {
            id.contains("space_bun") -> {
                drawCircle(color = fill, radius = headR * 0.96f, center = Offset(cx, headCy - headR * 0.10f))
                drawCircle(color = fill, radius = headR * 0.48f, center = Offset(cx - headR * 0.92f, headCy - headR * 1.10f))
                drawCircle(color = fill, radius = headR * 0.48f, center = Offset(cx + headR * 0.92f, headCy - headR * 1.10f))
            }
            id.contains("messy_bun") || id.contains("claw_clip") -> {
                drawCircle(color = fill, radius = headR * 0.96f, center = Offset(cx, headCy - headR * 0.12f))
                drawCircle(color = fill, radius = headR * 0.62f, center = Offset(cx, headCy - headR * 1.18f))
            }
            id.contains("afro") || id.contains("halo") -> {
                drawCircle(color = fill, radius = headR * 1.65f, center = Offset(cx, headCy - headR * 0.24f))
                drawCircle(color = headBrush.copy(alpha = 0.55f), radius = headR * 0.78f, center = Offset(cx, headCy + headR * 0.14f))
            }
            id.contains("cornrow") -> {
                drawCircle(color = fill.copy(alpha = 0.72f), radius = headR * 0.98f, center = Offset(cx, headCy - headR * 0.10f))
                for (r in -2..2) {
                    val rx = cx + r * headR * 0.30f
                    drawLine(
                        color = fill,
                        start = Offset(rx, headCy - headR * 1.05f),
                        end = Offset(rx * 0.96f + cx * 0.04f, headCy - headR * 0.12f),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            id.contains("dread") || id.contains("box_braid") -> {
                drawCircle(color = fill, radius = headR * 1.02f, center = Offset(cx, headCy - headR * 0.16f))
                for (dx in listOf(-0.98f, -0.58f, 0.58f, 0.98f)) {
                    drawLine(
                        color = fill,
                        start = Offset(cx + dx * headR * 0.85f, headCy - headR * 0.45f),
                        end = Offset(cx + dx * headR * 1.05f, headCy + headR * 1.55f),
                        strokeWidth = 3.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            id.contains("curly_fringe") -> {
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(cx - headR * 1.05f, headCy - headR * 1.48f),
                    size = Size(headR * 2.1f, headR * 1.15f),
                    cornerRadius = CornerRadius(headR * 0.6f, headR * 0.6f)
                )
            }
            id.contains("ponytail") -> {
                drawCircle(color = fill, radius = headR * 1.04f, center = Offset(cx, headCy - headR * 0.16f))
                val tailTopY = if (id.contains("high")) headCy - headR * 0.9f else headCy - headR * 0.15f
                val tail = Path().apply {
                    moveTo(cx + headR * 0.65f, tailTopY)
                    quadraticTo(cx + headR * 1.75f, tailTopY - headR * 0.2f, cx + headR * 1.45f, headCy + headR * 1.45f)
                    lineTo(cx + headR * 0.85f, headCy + headR * 1.15f)
                    close()
                }
                drawPath(tail, color = fill)
            }
            id.contains("braid") -> {
                drawCircle(color = fill, radius = headR * 1.02f, center = Offset(cx, headCy - headR * 0.15f))
                for (seg in 0 until 4) {
                    drawCircle(
                        color = fill,
                        radius = headR * (0.34f - seg * 0.04f),
                        center = Offset(cx + headR * 0.82f, headCy + headR * (0.35f + seg * 0.42f))
                    )
                }
            }
            category == "long" -> {
                val p = Path().apply {
                    moveTo(cx - headR * 1.15f, headCy + headR * 1.65f)
                    lineTo(cx - headR * 1.08f, headCy - headR * 0.45f)
                    quadraticTo(cx, headCy - headR * 1.65f, cx + headR * 1.08f, headCy - headR * 0.45f)
                    lineTo(cx + headR * 1.15f, headCy + headR * 1.65f)
                    lineTo(cx + headR * 0.62f, headCy + headR * 1.45f)
                    lineTo(cx + headR * 0.68f, headCy - headR * 0.12f)
                    quadraticTo(cx, headCy - headR * 0.72f, cx - headR * 0.68f, headCy - headR * 0.12f)
                    lineTo(cx - headR * 0.62f, headCy + headR * 1.45f)
                    close()
                }
                drawPath(p, color = fill)
            }
            category == "medium" -> {
                val p = Path().apply {
                    moveTo(cx - headR * 1.15f, headCy + headR * 0.88f)
                    lineTo(cx - headR * 1.08f, headCy - headR * 0.48f)
                    quadraticTo(cx, headCy - headR * 1.55f, cx + headR * 1.08f, headCy - headR * 0.48f)
                    lineTo(cx + headR * 1.15f, headCy + headR * 0.88f)
                    lineTo(cx + headR * 0.68f, headCy + headR * 0.70f)
                    lineTo(cx + headR * 0.68f, headCy - headR * 0.18f)
                    quadraticTo(cx, headCy - headR * 0.75f, cx - headR * 0.68f, headCy - headR * 0.18f)
                    lineTo(cx - headR * 0.68f, headCy + headR * 0.70f)
                    close()
                }
                drawPath(p, color = fill)
            }
            id.contains("pomp") || id.contains("quiff") -> {
                val p = Path().apply {
                    moveTo(cx - headR * 0.94f, headCy - headR * 0.25f)
                    quadraticTo(cx - headR * 0.85f, headCy - headR * 1.75f, cx + headR * 0.35f, headCy - headR * 1.68f)
                    quadraticTo(cx + headR * 1.10f, headCy - headR * 1.25f, cx + headR * 0.94f, headCy - headR * 0.25f)
                    quadraticTo(cx, headCy - headR * 0.75f, cx - headR * 0.94f, headCy - headR * 0.25f)
                    close()
                }
                drawPath(p, color = fill)
            }
            else -> {
                val p = Path().apply {
                    moveTo(cx - headR * 0.98f, headCy - headR * 0.12f)
                    quadraticTo(cx - headR * 1.02f, headCy - headR * 1.38f, cx, headCy - headR * 1.38f)
                    quadraticTo(cx + headR * 1.02f, headCy - headR * 1.38f, cx + headR * 0.98f, headCy - headR * 0.12f)
                    quadraticTo(cx, headCy - headR * 0.72f, cx - headR * 0.98f, headCy - headR * 0.12f)
                    close()
                }
                drawPath(p, color = fill)
            }
        }
        drawCircle(
            color = highlight,
            radius = headR * 0.28f,
            center = Offset(cx - headR * 0.28f, headCy - headR * 0.92f)
        )
    }
}
