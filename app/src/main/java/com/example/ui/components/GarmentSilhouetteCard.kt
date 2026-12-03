package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.character.ClothingItem
import com.example.core.character.GarmentStyleSpec
import com.example.ui.Strings
import com.example.ui.theme.LuxuryColors

@Composable
fun GarmentSilhouetteCard(
    item: ClothingItem,
    label: String,
    primaryHex: String,
    secondaryHex: String?,
    styleSpec: GarmentStyleSpec?,
    isSelected: Boolean,
    isWorn: Boolean,
    lang: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = parseHexColorOrDefault(primaryHex, LuxuryColors.VioletBright)
    val secondaryColor = parseHexColorOrDefault(secondaryHex ?: primaryHex, primaryColor)
    val effectiveStyle = styleSpec ?: item.style ?: GarmentStyleSpec()

    val borderColor by animateColorAsState(
        targetValue = if (isSelected) LuxuryColors.VioletBright else LuxuryColors.HairlineBorder,
        label = "garmentCardBorder"
    )
    val cardShape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .width(86.dp)
            .height(114.dp)
            .then(
                if (isSelected) {
                    Modifier.shadow(
                        elevation = 14.dp,
                        shape = cardShape,
                        ambientColor = LuxuryColors.VioletStart,
                        spotColor = LuxuryColors.VioletStart
                    )
                } else {
                    Modifier
                }
            )
            .clip(cardShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (isSelected) Color(0xFF211B33) else LuxuryColors.CardElevated,
                        LuxuryColors.CardBg
                    )
                )
            )
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = borderColor,
                shape = cardShape
            )
            .clickable(onClick = onClick)
            .testTag("garment_card_${item.id}")
    ) {
        // Soft studio spotlight behind the garment silhouette
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 14.dp)
                .padding(bottom = 16.dp)
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = if (isSelected) 0.24f else 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.48f),
                    radius = size.maxDimension * 0.55f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.48f),
                radius = size.maxDimension * 0.55f
            )

            drawGarmentSilhouette(
                itemId = item.id,
                slot = item.slot,
                cut = effectiveStyle.cut,
                pattern = effectiveStyle.pattern,
                primary = primaryColor,
                secondary = secondaryColor
            )
        }

        // Wearing pill / dot indicator in top-right
        if (isWorn) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(LuxuryColors.VioletStart.copy(alpha = 0.92f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = Strings.t(lang, "wearingBadge"),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White
                )
            }
        } else if (effectiveStyle.cut != "default" && effectiveStyle.cut.isNotEmpty()) {
            // Subtle accent dot for styled cuts
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(LuxuryColors.CoolMint.copy(alpha = 0.75f))
            )
        }

        // Bottom frosted label bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xD9090A0F), Color(0xF2090A0F))
                    )
                )
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun DrawScope.drawGarmentSilhouette(
    itemId: String,
    slot: String,
    cut: String,
    pattern: String,
    primary: Color,
    secondary: Color
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f

    val path = Path()
    when {
        itemId in setOf("dress", "wrap_dress") -> {
            // Evening dress / maxi A-line silhouette (with V-neck plunge for wrap_dress)
            val neckDrop = if (itemId == "wrap_dress") h * 0.25f else h * 0.13f
            path.moveTo(cx - w * 0.16f, h * 0.06f)
            if (itemId == "wrap_dress") {
                path.lineTo(cx, neckDrop)
                path.lineTo(cx + w * 0.16f, h * 0.06f)
            } else {
                path.lineTo(cx - w * 0.08f, neckDrop)
                path.lineTo(cx + w * 0.08f, neckDrop)
                path.lineTo(cx + w * 0.16f, h * 0.06f)
            }
            path.lineTo(cx + w * 0.25f, h * 0.15f)
            path.lineTo(cx + w * 0.20f, h * 0.36f)
            path.lineTo(cx + w * 0.38f, h * 0.94f)
            path.quadraticTo(cx, h * 0.99f, cx - w * 0.38f, h * 0.94f)
            path.lineTo(cx - w * 0.20f, h * 0.36f)
            path.lineTo(cx - w * 0.25f, h * 0.15f)
            path.close()
        }

        itemId in setOf("cocktail_dress", "colorblock_midi", "satin_slip_dress") -> {
            // Tailored cocktail / slip / midi dress silhouette
            val isCocktail = itemId == "cocktail_dress" || itemId == "satin_slip_dress"
            val hemY = if (isCocktail) h * 0.78f else h * 0.87f
            val neckDrop = if (itemId == "satin_slip_dress") h * 0.24f else if (isCocktail) h * 0.19f else h * 0.21f
            path.moveTo(cx - w * 0.15f, h * 0.07f)
            path.quadraticTo(cx, neckDrop, cx + w * 0.15f, h * 0.07f)
            path.lineTo(cx + w * 0.24f, h * 0.16f)
            path.lineTo(cx + w * 0.19f, h * 0.38f)
            path.lineTo(cx + (if (isCocktail) w * 0.28f else w * 0.34f), hemY)
            path.quadraticTo(cx, hemY + h * 0.05f, cx - (if (isCocktail) w * 0.28f else w * 0.34f), hemY)
            path.lineTo(cx - w * 0.19f, h * 0.38f)
            path.lineTo(cx - w * 0.24f, h * 0.16f)
            path.close()
        }

        itemId == "sundress" -> {
            // Strappy flared sundress
            path.moveTo(cx - w * 0.14f, h * 0.07f)
            path.lineTo(cx - w * 0.11f, h * 0.18f)
            path.quadraticTo(cx, h * 0.24f, cx + w * 0.11f, h * 0.18f)
            path.lineTo(cx + w * 0.14f, h * 0.07f)
            path.lineTo(cx + w * 0.19f, h * 0.08f)
            path.lineTo(cx + w * 0.19f, h * 0.34f)
            path.lineTo(cx + w * 0.39f, h * 0.88f)
            path.quadraticTo(cx, h * 0.94f, cx - w * 0.39f, h * 0.88f)
            path.lineTo(cx - w * 0.19f, h * 0.34f)
            path.lineTo(cx - w * 0.19f, h * 0.08f)
            path.close()
        }

        slot == "top" -> {
            val isTank = itemId in setOf("tank_top", "ribbed_crop_tank", "satin_camisole") || cut == "tank"
            val isCrop = itemId in setOf("crop_tee", "cropped_hoodie", "ribbed_crop_tank", "satin_camisole") || cut == "crop"
            val isCap = itemId == "cap_sleeve_tee" || cut == "cap_sleeve"
            val isLong = itemId in setOf(
                "longsleeve_tee", "raglan_tee", "shirt", "striped_oxford", "crew_sweater",
                "hoodie", "cropped_hoodie", "colorblock_hoodie"
            ) || cut == "long_sleeve"
            val isWide = itemId in setOf("oversized_tee", "crew_sweater") || cut == "oversized"
            val hasHood = itemId in setOf("hoodie", "cropped_hoodie", "colorblock_hoodie")

            val waistY = if (isCrop) h * 0.64f else h * 0.88f
            val bodyHalfW = if (isWide) w * 0.27f else w * 0.23f
            val neckDrop = when {
                cut == "vneck" || itemId == "vneck_tee" -> h * 0.28f
                cut == "scoop" || itemId == "scoop_tee" -> h * 0.24f
                else -> h * 0.17f
            }

            if (isTank) {
                path.moveTo(cx - w * 0.15f, h * 0.10f)
                path.lineTo(cx - w * 0.09f, h * 0.21f)
                path.quadraticTo(cx, h * 0.26f, cx + w * 0.09f, h * 0.21f)
                path.lineTo(cx + w * 0.15f, h * 0.10f)
                path.lineTo(cx + w * 0.21f, h * 0.13f)
                path.lineTo(cx + bodyHalfW, h * 0.36f)
                path.lineTo(cx + bodyHalfW, waistY)
                path.lineTo(cx - bodyHalfW, waistY)
                path.lineTo(cx - bodyHalfW, h * 0.36f)
                path.lineTo(cx - w * 0.21f, h * 0.13f)
                path.close()
            } else {
                val topY = if (hasHood) h * 0.18f else h * 0.11f
                val sleeveTipX = when {
                    isLong -> w * 0.45f
                    isCap -> w * 0.34f
                    else -> w * 0.42f
                }
                val sleeveDropY = when {
                    isLong -> h * 0.68f
                    isCap -> h * 0.30f
                    else -> h * 0.38f
                }

                path.moveTo(cx - w * 0.12f, topY)
                if (cut == "vneck" || itemId == "vneck_tee") {
                    path.lineTo(cx, neckDrop)
                    path.lineTo(cx + w * 0.12f, topY)
                } else {
                    path.quadraticTo(cx, neckDrop, cx + w * 0.12f, topY)
                }
                path.lineTo(cx + w * 0.26f, topY + h * 0.05f)
                path.lineTo(cx + sleeveTipX, sleeveDropY)
                path.lineTo(cx + (if (isLong) w * 0.36f else w * 0.30f), sleeveDropY + h * 0.06f)
                path.lineTo(cx + bodyHalfW, topY + h * 0.22f)
                path.lineTo(cx + bodyHalfW, waistY)
                path.lineTo(cx - bodyHalfW, waistY)
                path.lineTo(cx - bodyHalfW, topY + h * 0.22f)
                path.lineTo(cx - (if (isLong) w * 0.36f else w * 0.30f), sleeveDropY + h * 0.06f)
                path.lineTo(cx - sleeveTipX, sleeveDropY)
                path.lineTo(cx - w * 0.26f, topY + h * 0.05f)
                path.close()
            }
        }

        slot == "bottom" -> {
            when (itemId) {
                "skirt", "mini_skirt", "pleated_midi", "sarong_skirt" -> {
                    val hemY = when (itemId) {
                        "mini_skirt" -> h * 0.62f
                        "pleated_midi" -> h * 0.89f
                        else -> h * 0.84f
                    }
                    val flareW = if (itemId == "mini_skirt") w * 0.34f else w * 0.38f
                    path.moveTo(cx - w * 0.20f, h * 0.16f)
                    path.lineTo(cx + w * 0.20f, h * 0.16f)
                    path.lineTo(cx + flareW, hemY)
                    path.quadraticTo(cx, hemY + h * 0.06f, cx - flareW, hemY)
                    path.close()
                }
                "shorts", "athletic_shorts", "board_shorts" -> {
                    val legBottom = if (itemId == "athletic_shorts") h * 0.62f else h * 0.68f
                    path.moveTo(cx - w * 0.22f, h * 0.16f)
                    path.lineTo(cx + w * 0.22f, h * 0.16f)
                    path.lineTo(cx + w * 0.32f, legBottom)
                    path.lineTo(cx + w * 0.07f, legBottom)
                    path.lineTo(cx, h * 0.44f)
                    path.lineTo(cx - w * 0.07f, legBottom)
                    path.lineTo(cx - w * 0.32f, legBottom)
                    path.close()
                }
                else -> {
                    // Jeans / Chinos / Cargo / Tailored Trousers
                    val hemW = if (itemId == "cargo_pants") w * 0.32f else w * 0.28f
                    path.moveTo(cx - w * 0.21f, h * 0.10f)
                    path.lineTo(cx + w * 0.21f, h * 0.10f)
                    path.lineTo(cx + hemW, h * 0.92f)
                    path.lineTo(cx + w * 0.09f, h * 0.92f)
                    path.lineTo(cx, h * 0.38f)
                    path.lineTo(cx - w * 0.09f, h * 0.92f)
                    path.lineTo(cx - hemW, h * 0.92f)
                    path.close()
                }
            }
        }

        slot == "outerwear" -> {
            val isLong = itemId in setOf("trenchcoat", "duster_coat", "camel_overcoat")
            val isCropped = itemId in setOf("cropped_jacket", "bomber_jacket")
            val hemY = when {
                isLong -> h * 0.94f
                isCropped -> h * 0.66f
                else -> h * 0.80f
            }
            path.moveTo(cx - w * 0.14f, h * 0.09f)
            path.lineTo(cx, h * 0.24f)
            path.lineTo(cx + w * 0.14f, h * 0.09f)
            path.lineTo(cx + w * 0.28f, h * 0.16f)
            path.lineTo(cx + w * 0.44f, h * 0.68f)
            path.lineTo(cx + w * 0.34f, h * 0.72f)
            path.lineTo(cx + w * 0.26f, h * 0.38f)
            path.lineTo(cx + (if (isLong) w * 0.34f else w * 0.27f), hemY)
            path.lineTo(cx - (if (isLong) w * 0.34f else w * 0.27f), hemY)
            path.lineTo(cx - w * 0.26f, h * 0.38f)
            path.lineTo(cx - w * 0.34f, h * 0.72f)
            path.lineTo(cx - w * 0.44f, h * 0.68f)
            path.lineTo(cx - w * 0.28f, h * 0.16f)
            path.close()
        }

        slot == "shoes" -> {
            val shaftTop = when (itemId) {
                "boots", "chelsea_boots" -> h * 0.16f
                "high_top_trainers" -> h * 0.33f
                else -> h * 0.50f
            }
            path.moveTo(cx - w * 0.18f, shaftTop)
            path.lineTo(cx + w * 0.08f, shaftTop)
            path.lineTo(cx + w * 0.10f, h * 0.64f)
            path.quadraticTo(cx + w * 0.36f, h * 0.68f, cx + w * 0.38f, h * 0.82f)
            path.lineTo(cx - w * 0.22f, h * 0.82f)
            path.close()
        }

        else -> {
            // Underwear / Bra
            if (slot == "bra") {
                path.moveTo(cx - w * 0.20f, h * 0.20f)
                path.lineTo(cx - w * 0.15f, h * 0.44f)
                path.lineTo(cx + w * 0.15f, h * 0.44f)
                path.lineTo(cx + w * 0.20f, h * 0.20f)
                path.lineTo(cx + w * 0.28f, h * 0.22f)
                path.lineTo(cx + w * 0.30f, h * 0.66f)
                path.quadraticTo(cx, h * 0.74f, cx - w * 0.30f, h * 0.66f)
                path.lineTo(cx - w * 0.28f, h * 0.22f)
                path.close()
            } else {
                path.moveTo(cx - w * 0.28f, h * 0.30f)
                path.lineTo(cx + w * 0.28f, h * 0.30f)
                path.lineTo(cx + w * 0.30f, h * 0.60f)
                path.lineTo(cx + w * 0.08f, h * 0.72f)
                path.lineTo(cx - w * 0.08f, h * 0.72f)
                path.lineTo(cx - w * 0.30f, h * 0.60f)
                path.close()
            }
        }
    }

    val topSheen = lerp(primary, Color.White, 0.18f)
    val deepTone = lerp(primary, Color.Black, 0.22f)

    clipPath(path) {
        drawRect(
            brush = Brush.verticalGradient(listOf(topSheen, primary, deepTone))
        )

        when (pattern) {
            "stripes", "breton" -> {
                val step = h * if (pattern == "breton") 0.085f else 0.11f
                var y = h * 0.14f
                while (y < h) {
                    drawRect(
                        color = secondary.copy(alpha = 0.78f),
                        topLeft = Offset(0f, y),
                        size = Size(w, step * 0.42f)
                    )
                    y += step
                }
            }
            "pinstripe" -> {
                var x = w * 0.12f
                while (x < w * 0.9f) {
                    drawLine(
                        color = secondary.copy(alpha = 0.65f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1.5f
                    )
                    x += w * 0.11f
                }
            }
            "raglan" -> {
                drawRect(
                    color = secondary.copy(alpha = 0.85f),
                    topLeft = Offset(0f, 0f),
                    size = Size(w * 0.28f, h)
                )
                drawRect(
                    color = secondary.copy(alpha = 0.85f),
                    topLeft = Offset(w * 0.72f, 0f),
                    size = Size(w * 0.28f, h)
                )
            }
            "colorblock" -> {
                drawRect(
                    color = secondary.copy(alpha = 0.82f),
                    topLeft = Offset(0f, h * 0.56f),
                    size = Size(w, h * 0.44f)
                )
            }
            "ombre" -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.Transparent, secondary.copy(alpha = 0.85f))
                    )
                )
            }
            "chest_band" -> {
                drawRect(
                    color = secondary.copy(alpha = 0.88f),
                    topLeft = Offset(0f, h * 0.34f),
                    size = Size(w, h * 0.11f)
                )
            }
            "hem_trim" -> {
                drawRect(
                    color = secondary.copy(alpha = 0.85f),
                    topLeft = Offset(0f, h * 0.74f),
                    size = Size(w, h * 0.08f)
                )
            }
        }

        // Studio rim highlight for crisp depth
        drawLine(
            color = Color.White.copy(alpha = 0.22f),
            start = Offset(cx - w * 0.14f, h * 0.15f),
            end = Offset(cx - w * 0.08f, h * 0.72f),
            strokeWidth = 2.5f,
            cap = StrokeCap.Round
        )
    }

    // Silhouette outline
    drawPath(
        path = path,
        color = Color.White.copy(alpha = 0.26f),
        style = Stroke(width = 1.4f)
    )

    // Extra detail accents outside clip (hood / collar / shoe sole)
    if (itemId in setOf("hoodie", "cropped_hoodie")) {
        drawRoundRect(
            color = primary.copy(alpha = 0.9f),
            topLeft = Offset(cx - w * 0.14f, h * 0.06f),
            size = Size(w * 0.28f, h * 0.15f),
            cornerRadius = CornerRadius(12f, 12f)
        )
    } else if (slot == "shoes") {
        drawRoundRect(
            color = secondary,
            topLeft = Offset(cx - w * 0.22f, h * 0.78f),
            size = Size(w * 0.60f, h * 0.09f),
            cornerRadius = CornerRadius(6f, 6f)
        )
    }
}
