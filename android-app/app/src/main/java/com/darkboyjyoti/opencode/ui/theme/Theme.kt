package com.darkboyjyoti.opencode.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.R

// Claude-inspired warm charcoal & terracotta palette
val ClaudeBg = Color(0xFF1A1916)
val ClaudeSurface = Color(0xFF22211D)
val ClaudeCard = Color(0xFF2A2925)
val ClaudeElevated = Color(0xFF33312C)
val ClaudeBorder = Color(0xFF3C3A34)

val ClaudeAccent = Color(0xFFD97757)       // Warm terracotta coral
val ClaudeAccentSoft = Color(0xFF3D2A23)
val ClaudeCyan = Color(0xFF7DD3FC)
val EmeraldOk = Color(0xFF4ADE80)
val AmberWarn = Color(0xFFFBBF24)
val CoralError = Color(0xFFF87171)
val VioletSkill = Color(0xFFC4B5FD)

val TextPrimary = Color(0xFFEDE9E0)
val TextSecondary = Color(0xFFA8A399)
val TextMuted = Color(0xFF78746B)

// Backwards-compatible aliases used across screens
val ObsidianBg = ClaudeBg
val ObsidianSurface = ClaudeSurface
val ObsidianCard = ClaudeCard
val ObsidianElevated = ClaudeElevated
val ObsidianBorder = ClaudeBorder
val ElectricBlue = ClaudeAccent
val ElectricCyan = ClaudeAccent

@OptIn(ExperimentalTextApi::class)
val InterFontFamily = FontFamily(
    Font(
        resId = R.font.inter_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.inter_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.inter_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.inter_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
)

@OptIn(ExperimentalTextApi::class)
val MonoFontFamily = FontFamily(
    Font(
        resId = R.font.jetbrains_mono_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.jetbrains_mono_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
)

private val ClaudeDarkColors = darkColorScheme(
    primary = ClaudeAccent,
    onPrimary = Color(0xFF1F120C),
    primaryContainer = ClaudeAccentSoft,
    onPrimaryContainer = Color(0xFFFCE4DA),
    secondary = Color(0xFFC4B5FD),
    onSecondary = Color(0xFF1B142E),
    secondaryContainer = Color(0xFF2D2740),
    onSecondaryContainer = Color(0xFFEDE9FE),
    tertiary = EmeraldOk,
    background = ClaudeBg,
    onBackground = TextPrimary,
    surface = ClaudeSurface,
    onSurface = TextPrimary,
    surfaceVariant = ClaudeCard,
    onSurfaceVariant = TextSecondary,
    outline = ClaudeBorder,
    error = CoralError,
    onError = Color.White,
)

private val ClaudeLightColors = lightColorScheme(
    primary = Color(0xFFC15F3C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF7E4DC),
    onPrimaryContainer = Color(0xFF3E180A),
    secondary = Color(0xFF6D5BD0),
    background = Color(0xFFF5F4EF),
    onBackground = Color(0xFF1F1E1A),
    surface = Color(0xFFECEAE2),
    onSurface = Color(0xFF1F1E1A),
    surfaceVariant = Color(0xFFE5E2D8),
    onSurfaceVariant = Color(0xFF5D5A52),
    outline = Color(0xFFD5D1C5),
    error = Color(0xFFDC2626),
)

private val ClaudeTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.15).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun OpenCodeTheme(
    dynamicColor: Boolean = false,
    lightTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (lightTheme) dynamicLightColorScheme(ctx) else dynamicDarkColorScheme(ctx)
        lightTheme -> ClaudeLightColors
        else -> ClaudeDarkColors
    }

    MaterialTheme(
        colorScheme = colors,
        typography = ClaudeTypography,
        content = content,
    )
}
