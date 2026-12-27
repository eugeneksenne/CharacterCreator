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

// Findlyts Build My Look typography: Inter throughout, JetBrains Mono for compact hex/numeric codes
val InterFont = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)
val DisplayFont = InterFont
val BodyFont = InterFont
val MonoFont = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Medium))

// Findlyts clean dark editorial palette (no neon effects, no purple card outlines or glow)
object LuxuryColors {
    val Obsidian = Color(0xFF0A0B0E)
    val StageTop = Color(0xFF101218)
    val SheetBg = Color(0xFF0E1015)
    val CardBg = Color(0xFF14161D)
    val CardElevated = Color(0xFF1C1F28)
    val PillBg = Color(0xFF171A22)
    val GlassBg = Color(0xC9101217)
    val GlassBgStrong = Color(0xE6101217)
    val GlassStroke = Color(0x22FFFFFF)
    val HairlineBorder = Color(0xFF282C38)
    val SubtleDivider = Color(0x16FFFFFF)

    // Refined neutral platinum/graphite accents mapped onto existing token names
    val VioletStart = Color(0xFFE8EAF0)
    val VioletEnd = Color(0xFFC8CDD8)
    val VioletBright = Color(0xFFF4F5F8)
    val VioletGlow = Color(0x22FFFFFF)
    val CoolMint = Color(0xFF7DD3C0)
    val HandleBar = Color(0x47FFFFFF)
    val OnAccent = Color(0xFF0B0D12)
}

object FindlytsColors {
    val Canvas = Color(0xFF0A0B0E)
    val Surface = Color(0xFF111319)
    val Card = Color(0xFF151820)
    val CardHover = Color(0xFF1D202A)
    val Stroke = Color(0xFF262A36)
    val StrokeActive = Color(0xFFD8DCE6)
    val TextPrimary = Color(0xFFF5F6F9)
    val TextSecondary = Color(0xFF9EA5B5)
    val TextMuted = Color(0xFF6E7586)
    val Accent = Color(0xFFF2F3F7)
    val OnAccent = Color(0xFF0A0B0E)
    val Positive = Color(0xFF7DD3C0)
    val Warning = Color(0xFFE5B567)
    val HotTag = Color(0xFFE29578)
    val CasualTag = Color(0xFFA7B4C9)
}

private val FindlytsDarkColorScheme = darkColorScheme(
    primary = Color(0xFFF2F3F7),
    onPrimary = Color(0xFF0A0B0E),
    primaryContainer = Color(0xFF232732),
    onPrimaryContainer = Color(0xFFF5F6F9),
    secondary = Color(0xFFB8BFCE),
    onSecondary = Color(0xFF12141A),
    secondaryContainer = Color(0xFF1E222C),
    onSecondaryContainer = Color(0xFFE8EBF2),
    tertiary = Color(0xFF7DD3C0),
    onTertiary = Color(0xFF08241E),
    background = Color(0xFF0A0B0E),
    onBackground = Color(0xFFF5F6F9),
    surface = Color(0xFF0E1015),
    onSurface = Color(0xFFF5F6F9),
    surfaceVariant = Color(0xFF1C1F28),
    onSurfaceVariant = Color(0xFF9EA5B5),
    surfaceContainerLowest = Color(0xFF060709),
    surfaceContainerLow = Color(0xFF101218),
    surfaceContainer = Color(0xFF14161D),
    surfaceContainerHigh = Color(0xFF1C1F28),
    surfaceContainerHighest = Color(0xFF252935),
    outline = Color(0xFF343947),
    outlineVariant = Color(0xFF232732),
    error = Color(0xFFEF6C6C),
    onError = Color(0xFF2D0A0A),
    errorContainer = Color(0xFF3A161A),
    onErrorContainer = Color(0xFFFFDADA)
)

private val FindlytsTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFont,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp
    )
)

private val FindlytsShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun CharacterCreatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FindlytsDarkColorScheme,
        typography = FindlytsTypography,
        shapes = FindlytsShapes,
        content = content
    )
}
