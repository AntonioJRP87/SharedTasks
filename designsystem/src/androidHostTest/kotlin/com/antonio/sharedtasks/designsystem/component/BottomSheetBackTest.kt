package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import com.antonio.sharedtasks.designsystem.setThemedContent
import org.robolectric.shadows.ShadowDialog
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class BottomSheetBackTest : ComposeTestBase() {

    @Test
    fun theAndroidBackButtonClosesTheSheet() = runComposeUiTest {
        var dismissed = 0
        setThemedContent {
            var open by remember { mutableStateOf(true) }
            if (open) {
                BottomSheet(onDismiss = {
                    open = false
                    dismissed++
                }, title = "Posponer o reasignar") {
                    BasicText("Contenido")
                }
            }
        }
        waitForIdle()

        runOnUiThread { ShadowDialog.getLatestDialog()!!.onBackPressed() }
        waitForIdle()

        assertEquals(1, dismissed)
        onNode(hasText("Posponer o reasignar")).assertDoesNotExist()
    }
}
