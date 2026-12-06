package com.darkboyjyoti.opencode.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.R
import com.darkboyjyoti.opencode.data.ColorTheme
import com.darkboyjyoti.opencode.data.ThemeMode

// Brand & Semantic Accents (Claude terracotta + crisp semantic colors)
val ClaudeAccent = Color(0xFFD97757)
val EmeraldOk = Color(0xFF22C55E)
val AmberWarn = Color(0xFFF59E0B)
val CoralError = Color(0xFFEF4444)
val VioletSkill = Color(0xFF8B5CF6)

// Claude Dark (unified warm-neutral charcoal matching reference screenshots)
private val DarkChrome = Color(0xFF141414)       // Outer top chrome
private val DarkCanvas = Color(0xFF191918)       // Main chat sheet & seamless bottom bar
private val DarkCard = Color(0xFF242422)         // Elevated pills / composer / cards
private val DarkBorder = Color(0xFF363633)
private val DarkTextPrimary = Color(0xFFF4F3EE)
private val DarkTextSecondary = Color(0xFFA6A59E)

// Claude Light (warm alabaster/white matching reference screenshots)
private val LightChrome = Color(0xFFF2F0EA)      // Outer top chrome
private val LightCanvas = Color(0xFFFAF9F6)      // Main chat sheet & seamless bottom bar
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
    secondaryContainer = Color(0xFF2D2D2A),      // Subtle elevated pill highlight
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
    secondaryContainer = Color(0xFFEBE8E0),      // Subtle elevated pill highlight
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

// Gemini (Google Blue + Clean Slate Dark / Crisp Cool White Light)
private val GeminiDarkScheme = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF0A192F),
    primaryContainer = Color(0xFF1B2C47),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF131314),
    secondaryContainer = Color(0xFF282A2C),
    onSecondaryContainer = Color(0xFFE3E3E3),
    tertiary = EmeraldOk,
    background = Color(0xFF0E0E0F),
    onBackground = Color(0xFFE3E3E3),
    surface = Color(0xFF131314),
    onSurface = Color(0xFFE3E3E3),
    surfaceVariant = Color(0xFF1E1F20),
    onSurfaceVariant = Color(0xFFA8C7FA).copy(alpha = 0.72f),
    outline = Color(0xFF333537),
    error = CoralError,
    onError = Color.White,
)

private val GeminiLightScheme = lightColorScheme(
    primary = Color(0xFF1A73E8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF1F1F1F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9EEF6),
    onSecondaryContainer = Color(0xFF1F1F1F),
    tertiary = Color(0xFF16A34A),
    background = Color(0xFFF0F4F9),
    onBackground = Color(0xFF1F1F1F),
    surface = Color(0xFFF8FAFD),
    onSurface = Color(0xFF1F1F1F),
    surfaceVariant = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF5F6368),
    outline = Color(0xFFDDE3EA),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

// ChatGPT (OpenAI Emerald + Neutral Charcoal Dark / Pure Clean White Light)
private val ChatGptDarkScheme = darkColorScheme(
    primary = Color(0xFF10A37F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF13332B),
    onPrimaryContainer = Color(0xFFC8F5E9),
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF171717),
    secondaryContainer = Color(0xFF2F2F2F),
    onSecondaryContainer = Color(0xFFECECEC),
    tertiary = EmeraldOk,
    background = Color(0xFF171717),
    onBackground = Color(0xFFECECEC),
    surface = Color(0xFF212121),
    onSurface = Color(0xFFECECEC),
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFFB4B4B4),
    outline = Color(0xFF3E3E3E),
    error = CoralError,
    onError = Color.White,
)

private val ChatGptLightScheme = lightColorScheme(
    primary = Color(0xFF10A37F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCF7EF),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFF0D0D0D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0F0F0),
    onSecondaryContainer = Color(0xFF0D0D0D),
    tertiary = Color(0xFF16A34A),
    background = Color(0xFFF5F5F5),
    onBackground = Color(0xFF0D0D0D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0D0D0D),
    surfaceVariant = Color(0xFFF9F9F9),
    onSurfaceVariant = Color(0xFF5D5D5D),
    outline = Color(0xFFE5E5E5),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

// OpenCode (Electric Indigo + Deep Terminal Midnight Dark / Crisp Studio Light)
private val OpenCodeDarkScheme = darkColorScheme(
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF0F1123),
    primaryContainer = Color(0xFF1E2240),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFFF8FAFC),
    onSecondary = Color(0xFF0D0F12),
    secondaryContainer = Color(0xFF1C2128),
    onSecondaryContainer = Color(0xFFE6EDF3),
    tertiary = Color(0xFF34D399),
    background = Color(0xFF090B0E),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF0D1117),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF161B22),
    onSurfaceVariant = Color(0xFF8B949E),
    outline = Color(0xFF30363D),
    error = CoralError,
    onError = Color.White,
)

private val OpenCodeLightScheme = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0F172A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAECEF),
    onSecondaryContainer = Color(0xFF0F172A),
    tertiary = Color(0xFF059669),
    background = Color(0xFFF1F3F6),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF9FAFB),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

private val ClaudeTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 27.sp,
        lineHeight = 35.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.5.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.15).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 26.sp,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    ),
    labelMedium = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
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
fun resolveIsDarkTheme(themeMode: ThemeMode): Boolean {
    return when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
}

@Composable
fun OpenCodeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorTheme: ColorTheme = ColorTheme.CLAUDE,
    content: @Composable () -> Unit,
) {
    val isDark = resolveIsDarkTheme(themeMode)
    val scheme = when (colorTheme) {
        ColorTheme.CLAUDE -> if (isDark) ClaudeDarkScheme else ClaudeLightScheme
        ColorTheme.GEMINI -> if (isDark) GeminiDarkScheme else GeminiLightScheme
        ColorTheme.CHATGPT -> if (isDark) ChatGptDarkScheme else ChatGptLightScheme
        ColorTheme.OPENCODE -> if (isDark) OpenCodeDarkScheme else OpenCodeLightScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = ClaudeTypography,
        content = content,
    )
}
