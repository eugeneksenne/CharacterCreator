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

private val StudioDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CA4EC),
    onPrimary = Color(0xFF0E203D),
    primaryContainer = Color(0xFF283A5A),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFFD8A47F),
    onSecondary = Color(0xFF2F1B0D),
    secondaryContainer = Color(0xFF423125),
    onSecondaryContainer = Color(0xFFFFDCC4),
    tertiary = Color(0xFF8CCFB9),
    onTertiary = Color(0xFF0A2E23),
    background = Color(0xFF16181D),
    onBackground = Color(0xFFE7E9EF),
    surface = Color(0xFF1E2128),
    onSurface = Color(0xFFE7E9EF),
    surfaceVariant = Color(0xFF292D36),
    onSurfaceVariant = Color(0xFFB3B9C6),
    surfaceContainerLowest = Color(0xFF121418),
    surfaceContainerLow = Color(0xFF1A1D23),
    surfaceContainer = Color(0xFF21242C),
    surfaceContainerHigh = Color(0xFF282C36),
    surfaceContainerHighest = Color(0xFF323744),
    outline = Color(0xFF565E70),
    outlineVariant = Color(0xFF373C49),
    error = Color(0xFFE57373),
    onError = Color(0xFF3B0909)
)

private val StudioTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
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

private val StudioShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

@Composable
fun CharacterCreatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
