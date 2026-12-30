package com.darkboyjyoti.opencode.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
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

// Shared OpenCode neutral surfaces. Every color theme uses this same neutral ramp
// so rounded cards, backgrounds, and outlines stay consistent; only accents change.
private val NeutralDarkScheme = darkColorScheme(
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

private val NeutralLightScheme = lightColorScheme(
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

internal data class ColorThemeAccent(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
)

internal fun colorThemeAccent(colorTheme: ColorTheme, isDark: Boolean): ColorThemeAccent =
    when (colorTheme) {
        ColorTheme.OPENCODE -> if (isDark) {
            ColorThemeAccent(
                primary = Color(0xFF5C9CF5),
                onPrimary = Color(0xFF0A1426),
                primaryContainer = Color(0xFF1A2842),
                onPrimaryContainer = Color(0xFFD8E7FE),
            )
        } else {
            ColorThemeAccent(
                primary = Color(0xFF2563EB),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFDBEAFE),
                onPrimaryContainer = Color(0xFF1E3A8A),
            )
        }

        ColorTheme.CLAUDE -> if (isDark) {
            ColorThemeAccent(
                primary = Color(0xFFD97757),
                onPrimary = Color(0xFF1F0D06),
                primaryContainer = Color(0xFF382118),
                onPrimaryContainer = Color(0xFFFDE6DC),
            )
        } else {
            ColorThemeAccent(
                primary = Color(0xFFC96442),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFF9E6DF),
                onPrimaryContainer = Color(0xFF431A0C),
            )
        }

        ColorTheme.GEMINI -> if (isDark) {
            ColorThemeAccent(
                primary = Color(0xFFA8C7FA),
                onPrimary = Color(0xFF062E6F),
                primaryContainer = Color(0xFF1B2C47),
                onPrimaryContainer = Color(0xFFD3E3FD),
            )
        } else {
            ColorThemeAccent(
                primary = Color(0xFF1A73E8),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD3E3FD),
                onPrimaryContainer = Color(0xFF041E49),
            )
        }

        ColorTheme.CHATGPT -> if (isDark) {
            ColorThemeAccent(
                primary = Color(0xFF10A37F),
                onPrimary = Color(0xFF041F18),
                primaryContainer = Color(0xFF12332B),
                onPrimaryContainer = Color(0xFFC8F5E9),
            )
        } else {
            ColorThemeAccent(
                primary = Color(0xFF10A37F),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFDCF7EF),
                onPrimaryContainer = Color(0xFF064E3B),
            )
        }
    }

internal fun themeColorScheme(colorTheme: ColorTheme, isDark: Boolean): ColorScheme {
    val base = if (isDark) NeutralDarkScheme else NeutralLightScheme
    val accent = colorThemeAccent(colorTheme, isDark)
    return base.copy(
        primary = accent.primary,
        onPrimary = accent.onPrimary,
        primaryContainer = accent.primaryContainer,
        onPrimaryContainer = accent.onPrimaryContainer,
    )
}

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
    val baseScheme = themeColorScheme(colorTheme, isDark)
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
