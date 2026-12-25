package com.antonio.sharedtasks.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonio.sharedtasks.designsystem.a11y.LocalReducedMotion
import com.antonio.sharedtasks.designsystem.theme.AppColors
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.DarkColors
import com.antonio.sharedtasks.designsystem.theme.LightColors
import com.antonio.sharedtasks.designsystem.theme.resolveColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalTestApi::class)
class UiTestSupportTest : ComposeTestBase() {

    @Test
    fun showsTheContentInLightModeByDefault() = runComposeUiTest {
        var colors: AppColors? = null

        setThemedContent { colors = AppTheme.colors }
        waitForIdle()

        assertEquals(LightColors, colors)
    }

    @Test
    fun showsTheContentInDarkMode() = runComposeUiTest {
        var colors: AppColors? = null

        setThemedContent(darkTheme = true) { colors = AppTheme.colors }
        waitForIdle()

        assertEquals(DarkColors, colors)
    }

    @Test
    fun showsTheContentInHighContrast() = runComposeUiTest {
        var colors: AppColors? = null

        setThemedContent(darkTheme = false, highContrast = true) { colors = AppTheme.colors }
        waitForIdle()

        assertEquals(resolveColors(darkTheme = false, highContrast = true), colors)
    }

    @Test
    fun appliesTheRequestedTextScale() = runComposeUiTest {
        var fontScale: Float? = null

        setThemedContent(fontScale = 2f) { fontScale = LocalDensity.current.fontScale }
        waitForIdle()

        assertEquals(2f, fontScale)
    }

    @Test
    fun appliesTheRequestedReducedMotion() = runComposeUiTest {
        var reduced: Boolean? = null

        setThemedContent(reducedMotion = true) { reduced = LocalReducedMotion.current }
        waitForIdle()

        assertEquals(true, reduced)
    }

    @Test
    fun textThatFitsIsNotReportedAsOverflowing() = runComposeUiTest {
        setThemedContent { Text("Pasar la ITV del coche", fontSize = 16.sp) }
        waitForIdle()

        assertNoTextOverflow()
    }

    @Test
    fun textThatDoesNotFitIsReportedAsOverflowing() = runComposeUiTest {
        setThemedContent {
            Box(Modifier.size(width = 40.dp, height = 10.dp)) {
                Text("A very long text that cannot possibly fit here", fontSize = 20.sp)
            }
        }
        waitForIdle()

        assertFailsWith<AssertionError> { assertNoTextOverflow() }
    }

    private val longText = "Renovar el seguro del hogar antes de que venza la póliza actual"

    @Test
    fun textThatWrapsAndFitsIsNotReportedAsOverflowing() = runComposeUiTest {
        setThemedContent { Box(Modifier.size(width = 120.dp, height = 400.dp)) { Text(longText, fontSize = 16.sp) } }
        waitForIdle()

        assertNoTextOverflow()
    }

    @Test
    fun ellipsizedTextIsReportedAsOverflowing() = runComposeUiTest {
        setThemedContent {
            Box(Modifier.size(width = 120.dp, height = 400.dp)) {
                Text(longText, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        waitForIdle()

        assertFailsWith<AssertionError> { assertNoTextOverflow() }
    }

    @Test
    fun textInsideAFixedHeightIsReportedAsOverflowing() = runComposeUiTest {
        setThemedContent { Box(Modifier.size(width = 300.dp, height = 10.dp)) { Text("Pasar la ITV", fontSize = 20.sp) } }
        waitForIdle()

        assertFailsWith<AssertionError> { assertNoTextOverflow() }
    }

    @Test
    fun aWordWiderThanItsSpaceIsReportedAsOverflowing() = runComposeUiTest {
        setThemedContent { Box(Modifier.size(width = 20.dp, height = 200.dp)) { Text("Supercalifragilistico", fontSize = 16.sp) } }
        waitForIdle()

        assertFailsWith<AssertionError> { assertNoTextOverflow() }
    }

    @Test
    fun anEmptyTextFieldIsNotReportedAsCutOff() = runComposeUiTest {
        setThemedContent { BasicTextField(value = "", onValueChange = {}, singleLine = true) }
        waitForIdle()

        assertNoTextOverflow()
    }
}
