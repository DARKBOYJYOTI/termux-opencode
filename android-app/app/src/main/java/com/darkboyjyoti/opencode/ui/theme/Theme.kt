package com.darkboyjyoti.opencode.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.R

// Brand & Semantic Accents (exact Claude terracotta + crisp semantic colors)
val ClaudeAccent = Color(0xFFD97757)
val EmeraldOk = Color(0xFF22C55E)
val AmberWarn = Color(0xFFF59E0B)
val CoralError = Color(0xFFEF4444)
val VioletSkill = Color(0xFF8B5CF6)

// Claude Dark (exact neutral charcoal matching reference screenshots)
private val DarkChrome = Color(0xFF0E0E0E)       // Top/bottom chrome
private val DarkCanvas = Color(0xFF171717)       // Main chat sheet
private val DarkCard = Color(0xFF222222)         // Elevated pills / composer / cards
private val DarkBorder = Color(0xFF333333)
private val DarkTextPrimary = Color(0xFFF3F3F3)
private val DarkTextSecondary = Color(0xFFA3A3A3)

// Claude Light (exact warm alabaster/white matching reference screenshots)
private val LightChrome = Color(0xFFF2F0EA)      // Top/bottom chrome
private val LightCanvas = Color(0xFFFAF9F6)      // Main chat sheet
private val LightCard = Color(0xFFFFFFFF)        // Pure white pills / composer / cards
private val LightBorder = Color(0xFFE3E0D7)
private val LightTextPrimary = Color(0xFF171717)
private val LightTextSecondary = Color(0xFF63605A)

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

private val ClaudeDarkScheme = darkColorScheme(
    primary = ClaudeAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF34221B),
    onPrimaryContainer = Color(0xFFFDE6DC),
    secondary = Color(0xFFFFFFFF),               // Crisp white primary action circle in dark mode
    onSecondary = Color(0xFF141414),
    secondaryContainer = Color(0xFF292929),
    onSecondaryContainer = DarkTextPrimary,
    tertiary = EmeraldOk,
    background = DarkChrome,
    onBackground = DarkTextPrimary,
    surface = DarkCanvas,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkCard,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    error = CoralError,
    onError = Color.White,
)

private val ClaudeLightScheme = lightColorScheme(
    primary = Color(0xFFC96442),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF9E6DF),
    onPrimaryContainer = Color(0xFF431A0C),
    secondary = Color(0xFF141414),               // Crisp jet-black primary action circle in light mode
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEBE8E0),
    onSecondaryContainer = LightTextPrimary,
    tertiary = Color(0xFF16A34A),
    background = LightChrome,
    onBackground = LightTextPrimary,
    surface = LightCanvas,
    onSurface = LightTextPrimary,
    surfaceVariant = LightCard,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    error = Color(0xFFDC2626),
    onError = Color.White,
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
        fontSize = 20.sp,
        lineHeight = 26.sp,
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
fun claudeSwitchColors(): SwitchColors {
    val colors = MaterialTheme.colorScheme
    return SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = colors.primary,
        checkedBorderColor = colors.primary,
        uncheckedThumbColor = colors.onSurfaceVariant,
        uncheckedTrackColor = colors.secondaryContainer,
        uncheckedBorderColor = colors.outline,
    )
}

@Composable
fun OpenCodeTheme(
    lightTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (lightTheme) ClaudeLightScheme else ClaudeDarkScheme,
        typography = ClaudeTypography,
        content = content,
    )
}
