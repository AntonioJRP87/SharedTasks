package com.antonio.sharedtasks.designsystem.theme

/**
 * Decides whether the high contrast colors apply: when the app setting or the system setting is on.
 *
 * [appSetting] is the app's own switch; until a settings screen provides it, it is treated as off
 * and only the system setting counts (see [com.antonio.sharedtasks.designsystem.a11y.rememberSystemHighContrast]).
 */
fun resolveHighContrast(appSetting: Boolean = false, systemHighContrast: Boolean): Boolean =
    appSetting || systemHighContrast
