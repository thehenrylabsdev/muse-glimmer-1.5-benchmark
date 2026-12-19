package dev.thehenrylabs.museglimmer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object TelemetryColors {
    val Background = Color(0xFF07090F)
    val Surface = Color(0xFF0E131F)
    val SurfaceVariant = Color(0xFF151C2C)
    val SurfaceElevated = Color(0xFF1B2438)
    val Outline = Color(0xFF243047)
    val OutlineSubtle = Color(0xFF1A2336)

    val Cyan = Color(0xFF06B6D4)
    val CyanBright = Color(0xFF22D3EE)
    val Violet = Color(0xFF8B5CF6)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Rose = Color(0xFFF43F5E)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val MuseDarkColorScheme = darkColorScheme(
    primary = TelemetryColors.Cyan,
    onPrimary = Color(0xFF001F26),
    primaryContainer = Color(0xFF0A3240),
    onPrimaryContainer = TelemetryColors.CyanBright,
    secondary = TelemetryColors.Violet,
    onSecondary = Color(0xFF1D0B45),
    secondaryContainer = Color(0xFF26174F),
    onSecondaryContainer = Color(0xFFDDD6FE),
    tertiary = TelemetryColors.Emerald,
    onTertiary = Color(0xFF022C22),
    tertiaryContainer = Color(0xFF064E3B),
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = TelemetryColors.Background,
    onBackground = TelemetryColors.TextPrimary,
    surface = TelemetryColors.Surface,
    onSurface = TelemetryColors.TextPrimary,
    surfaceVariant = TelemetryColors.SurfaceVariant,
    onSurfaceVariant = TelemetryColors.TextSecondary,
    outline = TelemetryColors.Outline,
    outlineVariant = TelemetryColors.OutlineSubtle,
    error = TelemetryColors.Rose,
    onError = Color(0xFF33060E),
    errorContainer = Color(0xFF4C0519),
    onErrorContainer = Color(0xFFFECDD3),
    surfaceContainerLowest = TelemetryColors.Background,
    surfaceContainerLow = TelemetryColors.Surface,
    surfaceContainer = TelemetryColors.SurfaceVariant,
    surfaceContainerHigh = TelemetryColors.SurfaceElevated,
    surfaceContainerHighest = Color(0xFF202B42),
)

val TelemetryMonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
    letterSpacing = 0.sp,
)

private val MuseTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum",
    ),
)

@Composable
fun MuseGlimmerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MuseDarkColorScheme,
        typography = MuseTypography,
        content = content,
    )
}
