package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import kotlin.test.Test
import kotlin.test.assertEquals
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

@OptIn(ExperimentalTestApi::class)
class ReducedMotionIosTest : ComposeTestBase() {

    @Test
    fun iosReportsTheReduceMotionSettingOfTheSystem() = runComposeUiTest {
        var reported: Boolean? = null

        setContent { reported = rememberSystemReducedMotion() }
        waitForIdle()

        assertEquals(UIAccessibilityIsReduceMotionEnabled(), reported)
    }
}
