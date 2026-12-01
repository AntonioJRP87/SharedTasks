package com.antonio.sharedtasks.designsystem.theme

/**
 * Picks the color tokens for the current mode: light or dark, with the high contrast variant
 * applied on top when requested.
 */
fun resolveColors(darkTheme: Boolean, highContrast: Boolean): AppColors {
    val base = if (darkTheme) DarkColors else LightColors
    return if (highContrast) base.highContrast() else base
}
