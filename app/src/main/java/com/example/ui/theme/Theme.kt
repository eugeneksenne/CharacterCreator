package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

val DisplayFont = FontFamily(Font(R.font.space_grotesk, FontWeight.SemiBold))
val BodyFont = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
val MonoFont = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Medium))

object LuxuryColors {
    val Obsidian = Color(0xFF090A0F)
    val CardBg = Color(0xFF12141E)
    val CardElevated = Color(0xFF181B28)
    val PillBg = Color(0xFF161824)
    val HairlineBorder = Color(0xFF262B3D)
    val VioletStart = Color(0xFF7C3AED)
    val VioletEnd = Color(0xFF9D4EDD)
    val VioletBright = Color(0xFFA78BFA)
    val VioletGlow = Color(0x557C3AED)
    val CoolMint = Color(0xFF67E8F9)
}

private val LuxuryDarkColorScheme = darkColorScheme(
    primary = Color(0xFF8B5CF6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF2A1956),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = Color(0xFFC084FC),
    onSecondary = Color(0xFF1F0B38),
    secondaryContainer = Color(0xFF23193B),
    onSecondaryContainer = Color(0xFFF3E8FF),
    tertiary = Color(0xFF67E8F9),
    onTertiary = Color(0xFF06252C),
    background = Color(0xFF090A0F),
    onBackground = Color(0xFFF4F5FA),
    surface = Color(0xFF0B0C12),
    onSurface = Color(0xFFF4F5FA),
    surfaceVariant = Color(0xFF1D2030),
    onSurfaceVariant = Color(0xFF9EA4B8),
    surfaceContainerLowest = Color(0xFF06070B),
    surfaceContainerLow = Color(0xFF10121B),
    surfaceContainer = Color(0xFF131622),
    surfaceContainerHigh = Color(0xFF1A1E2D),
    surfaceContainerHighest = Color(0xFF23283B),
    outline = Color(0xFF34394E),
    outlineVariant = Color(0xFF222638),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0909),
    errorContainer = Color(0xFF45121B),
    onErrorContainer = Color(0xFFFEE2E2)
)

private val LuxuryTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

private val LuxuryShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun CharacterCreatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LuxuryDarkColorScheme,
        typography = LuxuryTypography,
        shapes = LuxuryShapes,
        content = content
    )
}
