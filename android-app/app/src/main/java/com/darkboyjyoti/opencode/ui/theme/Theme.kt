package com.darkboyjyoti.opencode.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val ObsidianBg = Color(0xFF090A0F)
val ObsidianSurface = Color(0xFF11131B)
val ObsidianCard = Color(0xFF181C27)
val ObsidianElevated = Color(0xFF212636)
val ObsidianBorder = Color(0xFF2A3144)

val ElectricBlue = Color(0xFF5B8DEF)
val ElectricCyan = Color(0xFF38BDF8)
val EmeraldOk = Color(0xFF34D399)
val AmberWarn = Color(0xFFF59E0B)
val CoralError = Color(0xFFEF4444)
val VioletSkill = Color(0xFFA78BFA)

val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)

private val OpenCodeDarkColors = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color(0xFF061224),
    primaryContainer = Color(0xFF1B2E52),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = ElectricCyan,
    onSecondary = Color(0xFF041C29),
    secondaryContainer = Color(0xFF163242),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = VioletSkill,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder,
    error = CoralError,
    onError = Color.White,
)

private val OpenCodeTypography = Typography(
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFamily = FontFamily.Monospace,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFamily = FontFamily.Monospace,
    ),
)

@Composable
fun OpenCodeTheme(
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(LocalContext.current)
    } else {
        OpenCodeDarkColors
    }

    MaterialTheme(
        colorScheme = colors,
        typography = OpenCodeTypography,
        content = content,
    )
}
