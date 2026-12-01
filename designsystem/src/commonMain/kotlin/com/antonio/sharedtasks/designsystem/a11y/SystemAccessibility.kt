package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.runtime.Composable

/**
 * Whether the operating system asks for high contrast, kept up to date while the app is open.
 *
 * iOS: the "Increase Contrast" accessibility setting. Android: always false, because there is no
 * standard system setting equivalent to it; there, only the app's own setting applies.
 */
@Composable
expect fun rememberSystemHighContrast(): Boolean
