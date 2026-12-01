package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import com.antonio.sharedtasks.designsystem.a11y.LocalReducedMotion
import com.antonio.sharedtasks.designsystem.a11y.rememberSystemReducedMotion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AppThemeTest : ComposeTestBase() {

    @Test
    fun providesTheLightTokensInLightMode() = runComposeUiTest {
        var colors: AppColors? = null

        setContent { SharedTasksTheme(darkTheme = false) { colors = AppTheme.colors } }
        waitForIdle()

        assertEquals(LightColors, colors)
    }

    @Test
    fun providesTheDarkTokensInDarkMode() = runComposeUiTest {
        var colors: AppColors? = null

        setContent { SharedTasksTheme(darkTheme = true) { colors = AppTheme.colors } }
        waitForIdle()

        assertEquals(DarkColors, colors)
    }

    @Test
    fun appliesHighContrastWhenTheAppSettingIsOn() = runComposeUiTest {
        var colors: AppColors? = null

        setContent { SharedTasksTheme(darkTheme = false, highContrast = true) { colors = AppTheme.colors } }
        waitForIdle()

        assertEquals(resolveColors(darkTheme = false, highContrast = true), colors)
    }

    @Test
    fun followsTheSystemDarkModeWhenItIsNotSpecified() = runComposeUiTest {
        var systemDark: Boolean? = null
        var colors: AppColors? = null

        setContent {
            systemDark = isSystemInDarkTheme()
            SharedTasksTheme { colors = AppTheme.colors }
        }
        waitForIdle()

        assertEquals(systemDark, colors?.isDark)
    }

    @Test
    fun updatesTheColorsWithoutRecreatingTheContentWhenTheModeChanges() = runComposeUiTest {
        var dark by mutableStateOf(false)
        var colors: AppColors? = null
        val remembered = mutableListOf<Any>()

        setContent {
            SharedTasksTheme(darkTheme = dark) {
                remembered += remember { Any() }
                colors = AppTheme.colors
            }
        }
        waitForIdle()
        assertEquals(LightColors, colors)

        dark = true
        waitForIdle()

        assertEquals(DarkColors, colors)
        assertTrue(remembered.size > 1, "The content should have recomposed")
        assertTrue(remembered.all { it === remembered.first() }, "The content was recreated")
    }

    @Test
    fun updatesTheColorsWhenHighContrastChanges() = runComposeUiTest {
        var highContrast by mutableStateOf(false)
        var colors: AppColors? = null

        setContent { SharedTasksTheme(darkTheme = true, highContrast = highContrast) { colors = AppTheme.colors } }
        waitForIdle()
        assertEquals(DarkColors, colors)

        highContrast = true
        waitForIdle()

        assertEquals(resolveColors(darkTheme = true, highContrast = true), colors)
    }

    @Test
    fun feedsMaterialWithTheLightTokens() = runComposeUiTest {
        var scheme: ColorScheme? = null

        setContent { SharedTasksTheme(darkTheme = false) { scheme = MaterialTheme.colorScheme } }
        waitForIdle()

        assertMaterialUsesTokens(scheme, LightColors)
    }

    @Test
    fun feedsMaterialWithTheDarkTokens() = runComposeUiTest {
        var scheme: ColorScheme? = null

        setContent { SharedTasksTheme(darkTheme = true) { scheme = MaterialTheme.colorScheme } }
        waitForIdle()

        assertMaterialUsesTokens(scheme, DarkColors)
    }

    @Test
    fun feedsMaterialWithTheHighContrastTokens() = runComposeUiTest {
        var scheme: ColorScheme? = null

        setContent { SharedTasksTheme(darkTheme = false, highContrast = true) { scheme = MaterialTheme.colorScheme } }
        waitForIdle()

        assertMaterialUsesTokens(scheme, resolveColors(darkTheme = false, highContrast = true))
    }

    @Test
    fun usesTheLightTokensOutsideAnyTheme() = runComposeUiTest {
        var colors: AppColors? = null

        setContent { colors = AppTheme.colors }
        waitForIdle()

        assertEquals(LightColors, colors)
    }

    @Test
    fun exposesTheTypeScaleInScalablePixels() = runComposeUiTest {
        var type: AppTypography? = null

        setContent { SharedTasksTheme(darkTheme = false) { type = AppTheme.type } }
        waitForIdle()

        assertEquals(28.sp, type?.screenTitle?.fontSize)
        assertEquals(16.sp, type?.body?.fontSize)
        assertEquals(14.sp, type?.label?.fontSize)
    }

    @Test
    fun usesTheBundledFontOnceItIsLoaded() = runComposeUiTest {
        var type: AppTypography? = null

        setContent { SharedTasksTheme(darkTheme = false) { type = AppTheme.type } }
        waitUntil(timeoutMillis = 10_000) { type?.body?.fontFamily != FontFamily.Default }

        assertNotEquals(FontFamily.Default, type?.body?.fontFamily)
        assertNotEquals(FontFamily.Default, type?.screenTitle?.fontFamily)
    }

    @Test
    fun usesTheSystemFontForTheTypeScaleOutsideAnyTheme() = runComposeUiTest {
        var type: AppTypography? = null

        setContent { type = AppTheme.type }
        waitForIdle()

        assertEquals(appTypography(FontFamily.Default), type)
    }

    @Test
    fun followsTheSystemReducedMotionWhenItIsNotSpecified() = runComposeUiTest {
        var system: Boolean? = null
        var provided: Boolean? = null

        setContent {
            system = rememberSystemReducedMotion()
            SharedTasksTheme { provided = LocalReducedMotion.current }
        }
        waitForIdle()

        assertEquals(system, provided)
    }

    @Test
    fun reducedMotionCanBeSetByTheTheme() = runComposeUiTest {
        var provided: Boolean? = null

        setContent { SharedTasksTheme(darkTheme = false, reducedMotion = true) { provided = LocalReducedMotion.current } }
        waitForIdle()

        assertEquals(true, provided)
    }

    @Test
    fun motionIsNotReducedOutsideAnyTheme() = runComposeUiTest {
        var provided: Boolean? = null

        setContent { provided = LocalReducedMotion.current }
        waitForIdle()

        assertEquals(false, provided)
    }

    private fun assertMaterialUsesTokens(scheme: ColorScheme?, colors: AppColors) {
        assertEquals(colors.primary, scheme?.primary)
        assertEquals(colors.onPrimary, scheme?.onPrimary)
        assertEquals(colors.primarySoft, scheme?.primaryContainer)
        assertEquals(colors.text, scheme?.onPrimaryContainer)
        assertEquals(colors.background, scheme?.background)
        assertEquals(colors.text, scheme?.onBackground)
        assertEquals(colors.surface, scheme?.surface)
        assertEquals(colors.text, scheme?.onSurface)
        assertEquals(colors.textSecondary, scheme?.onSurfaceVariant)
        assertEquals(colors.controlBorder, scheme?.outline)
        assertEquals(colors.border, scheme?.outlineVariant)
        assertEquals(colors.destructive, scheme?.error)
    }
}
