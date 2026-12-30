package com.darkboyjyoti.opencode.ui.theme

import androidx.compose.ui.graphics.Color
import com.darkboyjyoti.opencode.data.ColorTheme
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePaletteTest {
    @Test fun allColorThemesShareOpenCodeNeutralSurfacesInDarkMode() {
        val opencode = themeColorScheme(ColorTheme.OPENCODE, isDark = true)
        ColorTheme.values().forEach { theme ->
            val scheme = themeColorScheme(theme, isDark = true)
            assertEquals(Color(0xFF141414), scheme.background)
            assertEquals(Color(0xFF141414), scheme.surface)
            assertEquals(Color(0xFF1E1E1E), scheme.surfaceVariant)
            assertEquals(Color(0xFF262626), scheme.secondaryContainer)
            assertEquals(Color(0xFF2E2E2E), scheme.outline)
            assertEquals(Color(0xFFEEEEEE), scheme.onSurface)
            assertEquals(opencode.secondary, scheme.secondary)
            assertEquals(opencode.error, scheme.error)
        }
    }

    @Test fun allColorThemesShareOpenCodeNeutralSurfacesInLightMode() {
        val opencode = themeColorScheme(ColorTheme.OPENCODE, isDark = false)
        ColorTheme.values().forEach { theme ->
            val scheme = themeColorScheme(theme, isDark = false)
            assertEquals(Color(0xFFFFFFFF), scheme.background)
            assertEquals(Color(0xFFFFFFFF), scheme.surface)
            assertEquals(Color(0xFFF5F5F5), scheme.surfaceVariant)
            assertEquals(Color(0xFFEEEEEE), scheme.secondaryContainer)
            assertEquals(Color(0xFFE5E5E5), scheme.outline)
            assertEquals(Color(0xFF141414), scheme.onSurface)
            assertEquals(opencode.secondary, scheme.secondary)
            assertEquals(opencode.error, scheme.error)
        }
    }

    @Test fun colorThemesOnlyChangeAccentColors() {
        val darkPrimaries = ColorTheme.values().map { themeColorScheme(it, isDark = true).primary }
        val lightPrimaries = ColorTheme.values().map { themeColorScheme(it, isDark = false).primary }
        assertEquals(4, darkPrimaries.distinct().size)
        assertEquals(4, lightPrimaries.distinct().size)
        assertEquals(Color(0xFF5C9CF5), themeColorScheme(ColorTheme.OPENCODE, isDark = true).primary)
        assertEquals(Color(0xFF2563EB), themeColorScheme(ColorTheme.OPENCODE, isDark = false).primary)
        assertEquals(Color(0xFFD97757), themeColorScheme(ColorTheme.CLAUDE, isDark = true).primary)
        assertEquals(Color(0xFFC96442), themeColorScheme(ColorTheme.CLAUDE, isDark = false).primary)
        assertEquals(Color(0xFFA8C7FA), themeColorScheme(ColorTheme.GEMINI, isDark = true).primary)
        assertEquals(Color(0xFF1A73E8), themeColorScheme(ColorTheme.GEMINI, isDark = false).primary)
        assertEquals(Color(0xFF10A37F), themeColorScheme(ColorTheme.CHATGPT, isDark = true).primary)
        assertEquals(Color(0xFF10A37F), themeColorScheme(ColorTheme.CHATGPT, isDark = false).primary)
    }
}
