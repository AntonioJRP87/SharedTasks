package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import platform.UIKit.UIAccessibilityDarkerSystemColorsEnabled

@OptIn(ExperimentalTestApi::class)
class SystemHighContrastTest {

    @Test
    fun iosReportsTheIncreaseContrastSettingOfTheSystem() = runComposeUiTest {
        var reported: Boolean? = null

        setContent { reported = rememberSystemHighContrast() }
        waitForIdle()

        assertEquals(UIAccessibilityDarkerSystemColorsEnabled(), reported)
    }
}
