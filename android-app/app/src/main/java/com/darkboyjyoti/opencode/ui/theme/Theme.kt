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
import androidx.compose.ui.graphics.luminance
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

// Claude Dark (flat #1F1E1C warm charcoal matching Claude Desktop/Mobile)
private val DarkChrome = Color(0xFF1F1E1C)
private val DarkCanvas = Color(0xFF1F1E1C)
private val DarkCard = Color(0xFF2A2926)
private val DarkBorder = Color(0xFF3A3834)
private val DarkTextPrimary = Color(0xFFEEECE2)
private val DarkTextSecondary = Color(0xFFA6A49C)

// Claude Light (flat #FAF9F5 paper surface matching Claude Desktop/Mobile — no darker outer chrome frame)
private val LightChrome = Color(0xFFFAF9F5)
private val LightCanvas = Color(0xFFFAF9F5)
private val LightCard = Color(0xFFFFFFFF)
private val LightBorder = Color(0xFFE8E6DF)
private val LightTextPrimary = Color(0xFF141413)
private val LightTextSecondary = Color(0xFF6B6A65)

@OptIn(ExperimentalTextApi::class)
val InterFontFamily = FontFamily(
    Font(
        resId = R.font.google_sans_flex_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.google_sans_flex_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.google_sans_flex_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.google_sans_flex_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
)

val MonoFontFamily = FontFamily(
    Font(resId = R.font.jetbrains_mono_regular, weight = FontWeight.Normal),
    Font(resId = R.font.jetbrains_mono_medium, weight = FontWeight.Medium),
    Font(resId = R.font.jetbrains_mono_semibold, weight = FontWeight.SemiBold),
    Font(resId = R.font.jetbrains_mono_bold, weight = FontWeight.Bold),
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

// Gemini (Exact Google Gemini Android palette: untinted neutral #131314 dark / pure #FFFFFF light)
private val GeminiDarkScheme = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF1B2C47),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF131314),
    secondaryContainer = Color(0xFF282A2C),
    onSecondaryContainer = Color(0xFFE3E3E3),
    tertiary = EmeraldOk,
    background = Color(0xFF131314),
    onBackground = Color(0xFFE3E3E3),
    surface = Color(0xFF131314),
    onSurface = Color(0xFFE3E3E3),
    surfaceVariant = Color(0xFF1E1F20),
    onSurfaceVariant = Color(0xFFC4C7C5),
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
    secondaryContainer = Color(0xFFF0F4F9),
    onSecondaryContainer = Color(0xFF1F1F1F),
    tertiary = Color(0xFF16A34A),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1F1F1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F1F1F),
    surfaceVariant = Color(0xFFF0F4F9),
    onSurfaceVariant = Color(0xFF444746),
    outline = Color(0xFFE1E3E1),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

// ChatGPT (Exact ChatGPT Android palette: pure neutral #212121 dark / pure #FFFFFF light)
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
    background = Color(0xFF212121),
    onBackground = Color(0xFFECECEC),
    surface = Color(0xFF212121),
    onSurface = Color(0xFFECECEC),
    surfaceVariant = Color(0xFF2F2F2F),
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
    secondaryContainer = Color(0xFFF4F4F4),
    onSecondaryContainer = Color(0xFF0D0D0D),
    tertiary = Color(0xFF16A34A),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0D0D0D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0D0D0D),
    surfaceVariant = Color(0xFFF4F4F4),
    onSurfaceVariant = Color(0xFF5D5D5D),
    outline = Color(0xFFE5E5E5),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

// OpenCode (Exact OpenCode neutral grayscale ramp: #141414 dark / #FFFFFF light)
private val OpenCodeDarkScheme = darkColorScheme(
    primary = Color(0xFF5C9CF5),
    onPrimary = Color(0xFF0A1426),
    primaryContainer = Color(0xFF1A2842),
    onPrimaryContainer = Color(0xFFD8E7FE),
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF141414),
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xFFEEEEEE),
    tertiary = Color(0xFF68B977),
    background = Color(0xFF141414),
    onBackground = Color(0xFFEEEEEE),
    surface = Color(0xFF141414),
    onSurface = Color(0xFFEEEEEE),
    surfaceVariant = Color(0xFF1E1E1E),
    onSurfaceVariant = Color(0xFF9E9E9E),
    outline = Color(0xFF2E2E2E),
    error = CoralError,
    onError = Color.White,
)

private val OpenCodeLightScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF141414),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEEEEE),
    onSecondaryContainer = Color(0xFF141414),
    tertiary = Color(0xFF16A34A),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF141414),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141414),
    surfaceVariant = Color(0xFFF5F5F5),
    onSurfaceVariant = Color(0xFF5C5C5C),
    outline = Color(0xFFE5E5E5),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

private val ClaudeTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 25.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.35).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.5.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.15).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.5.sp,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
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
        disabledCheckedThumbColor = colors.onSurfaceVariant.copy(alpha = 0.55f),
        disabledCheckedTrackColor = colors.onSurface.copy(alpha = 0.14f),
        disabledCheckedBorderColor = colors.onSurface.copy(alpha = 0.18f),
        disabledUncheckedThumbColor = colors.onSurfaceVariant.copy(alpha = 0.38f),
        disabledUncheckedTrackColor = colors.onSurface.copy(alpha = 0.08f),
        disabledUncheckedBorderColor = colors.outline.copy(alpha = 0.35f),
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
    val baseScheme = when (colorTheme) {
        ColorTheme.CLAUDE -> if (isDark) ClaudeDarkScheme else ClaudeLightScheme
        ColorTheme.GEMINI -> if (isDark) GeminiDarkScheme else GeminiLightScheme
        ColorTheme.CHATGPT -> if (isDark) ChatGptDarkScheme else ChatGptLightScheme
        ColorTheme.OPENCODE -> if (isDark) OpenCodeDarkScheme else OpenCodeLightScheme
    }
    val scheme = baseScheme.copy(
        surfaceContainerLowest = baseScheme.background,
        surfaceContainerLow = baseScheme.surface,
        surfaceContainer = baseScheme.surfaceVariant,
        surfaceContainerHigh = baseScheme.surfaceVariant,
        surfaceContainerHighest = baseScheme.secondaryContainer,
        surfaceTint = Color.Transparent,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = ClaudeTypography,
        content = content,
    )
}

/**
 * Official OpenCode agent accent colors:
 * - build: Blue
 * - plan: Purple / Violet
 * - general: Emerald Green
 * - explore: Cyan
 * - custom agents: deterministic vibrant palette
 */
fun agentAccentColor(agentId: String?, isDark: Boolean): Color {
    val key = agentId?.trim()?.lowercase().orEmpty()
    return when (key) {
        "build", "" -> if (isDark) Color(0xFF5C9CF5) else Color(0xFF2563EB)
        "plan" -> if (isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED)
        "general" -> if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
        "explore" -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
        else -> {
            val palette = if (isDark) {
                listOf(
                    Color(0xFFFBBF24), // Amber
                    Color(0xFFF472B6), // Pink
                    Color(0xFF2DD4BF), // Teal
                    Color(0xFF818CF8), // Indigo
                    Color(0xFFFB923C), // Orange
                )
            } else {
                listOf(
                    Color(0xFFD97706), // Amber
                    Color(0xFFDB2777), // Pink
                    Color(0xFF0D9488), // Teal
                    Color(0xFF4F46E5), // Indigo
                    Color(0xFFEA580C), // Orange
                )
            }
            palette[(key.hashCode() and 0x7FFFFFFF) % palette.size]
        }
    }
}

@Composable
fun agentAccentColor(agentId: String?): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return agentAccentColor(agentId, isDark)
}
