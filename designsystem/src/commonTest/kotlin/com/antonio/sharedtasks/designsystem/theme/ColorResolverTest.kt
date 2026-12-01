package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ColorResolverTest {

    @Test
    fun lightWithoutHighContrastReturnsLightColors() {
        assertEquals(LightColors, resolveColors(darkTheme = false, highContrast = false))
    }

    @Test
    fun darkWithoutHighContrastReturnsDarkColors() {
        assertEquals(DarkColors, resolveColors(darkTheme = true, highContrast = false))
    }

    @Test
    fun lightHighContrastMakesSecondaryTextEqualToText() {
        val colors = resolveColors(darkTheme = false, highContrast = true)
        assertEquals(colors.text, colors.textSecondary)
    }

    @Test
    fun lightHighContrastDarkensControlBorder() {
        val colors = resolveColors(darkTheme = false, highContrast = true)
        assertEquals(Color(0xFF4A4850), colors.controlBorder)
    }

    @Test
    fun darkHighContrastMakesSecondaryTextEqualToText() {
        val colors = resolveColors(darkTheme = true, highContrast = true)
        assertEquals(colors.text, colors.textSecondary)
    }

    @Test
    fun darkHighContrastLightensControlBorder() {
        val colors = resolveColors(darkTheme = true, highContrast = true)
        assertEquals(Color(0xFFECEAF0), colors.controlBorder)
    }

    @Test
    fun highContrastChangesOnlySecondaryTextAndControlBorder() {
        listOf(LightColors, DarkColors).forEach { base ->
            val highContrast = resolveColors(darkTheme = base.isDark, highContrast = true)
            assertNotEquals(base, highContrast)
            assertEquals(
                base,
                highContrast.copy(
                    textSecondary = base.textSecondary,
                    controlBorder = base.controlBorder,
                ),
            )
        }
    }

    @Test
    fun highContrastChangesBothTokensInBothThemes() {
        listOf(LightColors, DarkColors).forEach { base ->
            val highContrast = resolveColors(darkTheme = base.isDark, highContrast = true)
            assertNotEquals(base.textSecondary, highContrast.textSecondary)
            assertNotEquals(base.controlBorder, highContrast.controlBorder)
        }
    }

    @Test
    fun resolvedColorsKeepTheThemeFlag() {
        assertFalse(resolveColors(darkTheme = false, highContrast = false).isDark)
        assertFalse(resolveColors(darkTheme = false, highContrast = true).isDark)
        assertTrue(resolveColors(darkTheme = true, highContrast = false).isDark)
        assertTrue(resolveColors(darkTheme = true, highContrast = true).isDark)
    }

    @Test
    fun lightAndDarkDifferInEveryBaseToken() {
        assertNotEquals(LightColors.background, DarkColors.background)
        assertNotEquals(LightColors.surface, DarkColors.surface)
        assertNotEquals(LightColors.text, DarkColors.text)
        assertNotEquals(LightColors.primary, DarkColors.primary)
        assertNotEquals(LightColors.onPrimary, DarkColors.onPrimary)
    }
}
