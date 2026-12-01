package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.antonio.sharedtasks.designsystem.a11y.LocalReducedMotion
import com.antonio.sharedtasks.designsystem.a11y.rememberSystemHighContrast
import com.antonio.sharedtasks.designsystem.a11y.rememberSystemReducedMotion

internal val LocalAppColors = staticCompositionLocalOf { LightColors }

/**
 * Wraps the UI with the app's design tokens.
 *
 * @param darkTheme follows the system dark mode unless told otherwise.
 * @param highContrast the app's own high contrast switch. The system setting (where it exists) is
 * always taken into account as well; see [resolveHighContrast].
 * @param reducedMotion follows the system "reduce motion" setting unless told otherwise.
 */
@Composable
fun SharedTasksTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    highContrast: Boolean = false,
    reducedMotion: Boolean = rememberSystemReducedMotion(),
    content: @Composable () -> Unit,
) {
    val colors = resolveColors(
        darkTheme = darkTheme,
        highContrast = resolveHighContrast(
            appSetting = highContrast,
            systemHighContrast = rememberSystemHighContrast(),
        ),
    )

    val typography = appTypography(rememberAtkinsonHyperlegible())

    CompositionLocalProvider(
        LocalAppColors provides colors,
        LocalAppTypography provides typography,
        LocalReducedMotion provides reducedMotion,
    ) {
        // Material3 is fed with the tokens so that its parts do not bring colors of their own.
        MaterialTheme(colorScheme = materialColorScheme(colors), content = content)
    }
}

/** Access to the design tokens: `AppTheme.colors.primary`, `AppTheme.type.body`. */
object AppTheme {
    val colors: AppColors
        @Composable @ReadOnlyComposable get() = LocalAppColors.current
    val type: AppTypography
        @Composable @ReadOnlyComposable get() = LocalAppTypography.current
}

private fun materialColorScheme(colors: AppColors): ColorScheme =
    if (colors.isDark) {
        darkColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            primaryContainer = colors.primarySoft,
            onPrimaryContainer = colors.text,
            background = colors.background,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.controlBorder,
            outlineVariant = colors.border,
            error = colors.destructive,
        )
    } else {
        lightColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            primaryContainer = colors.primarySoft,
            onPrimaryContainer = colors.text,
            background = colors.background,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.controlBorder,
            outlineVariant = colors.border,
            error = colors.destructive,
        )
    }
