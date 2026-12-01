package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SystemHighContrastAndroidTest : ComposeTestBase() {

    @Test
    fun androidNeverReportsSystemHighContrast() = runComposeUiTest {
        var reported: Boolean? = null

        setContent { reported = rememberSystemHighContrast() }
        waitForIdle()

        assertEquals(false, reported)
    }
}
