package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import platform.UIKit.UIAccessibilityDarkerSystemColorsEnabled
import kotlin.test.Test
import kotlin.test.assertEquals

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
