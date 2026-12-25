package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import com.antonio.sharedtasks.designsystem.assertNear
import com.antonio.sharedtasks.designsystem.assertNoTextOverflow
import com.antonio.sharedtasks.designsystem.capture
import com.antonio.sharedtasks.designsystem.isNear
import com.antonio.sharedtasks.designsystem.setThemedContent
import com.antonio.sharedtasks.designsystem.theme.AppColors
import com.antonio.sharedtasks.designsystem.theme.DarkColors
import com.antonio.sharedtasks.designsystem.theme.LightColors
import com.antonio.sharedtasks.designsystem.theme.Sizes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class BottomSheetTest : ComposeTestBase() {

    private val title = "Posponer o reasignar"
    private val subtitle = "Pasar la ITV del coche · vence el 19 nov"

    private class Probe {
        var dismissed = 0
        var focusManager: FocusManager? = null
    }

    private fun ComposeUiTest.openSheet(
        probe: Probe = Probe(),
        dark: Boolean = false,
        fontScale: Float = 1f,
        reducedMotion: Boolean = false,
        manualClock: Boolean = false,
        keyboardInput: Boolean = true,
        extraLines: Int = 12,
    ): Probe {
        if (manualClock) mainClock.autoAdvance = false
        setThemedContent(darkTheme = dark, fontScale = fontScale, reducedMotion = reducedMotion, keyboardInput = keyboardInput) {
            var open by remember { mutableStateOf(true) }
            val opener = remember { FocusRequester() }
            Box(Modifier.testTag("opener").focusRequester(opener).focusable().size(48.dp))
            if (open) {
                BottomSheet(
                    onDismiss = {
                        open = false
                        probe.dismissed++
                    },
                    title = title,
                    subtitle = subtitle,
                    modifier = Modifier.testTag("sheet"),
                    returnFocusTo = opener,
                ) {
                    probe.focusManager = LocalFocusManager.current
                    BasicText("Posponer 1 día")
                    BasicText("Reasignar a mi pareja")
                    repeat(extraLines) { BasicText("Opción extra número $it para llenar la hoja") }
                }
            }
        }
        if (manualClock) mainClock.advanceTimeByFrame() else waitForIdle()
        return probe
    }

    // --- Content ---

    @Test
    fun showsTheTitleTheSubtitleAndTheContent() = runComposeUiTest {
        openSheet()

        onNode(hasText(title)).assertExists()
        onNode(hasText(subtitle)).assertExists()
        onNode(hasText("Posponer 1 día")).assertExists()
    }

    // --- Announcement and focus (FR-24) ---

    @Test
    fun announcesItselfWithItsTitleAndTheTitleIsAHeading() = runComposeUiTest {
        openSheet()

        onNodeWithTag("sheet").assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title))
        onNode(hasText(title)).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun theFocusGoesToTheTitleWhenItOpens() = runComposeUiTest {
        openSheet()

        onNode(hasText(title)).assertIsFocused()
        onNodeWithTag("opener").assertIsNotFocused()
    }

    @Test
    fun theFocusGoesToTheTitleEvenWhenNoKeyboardIsInUse() = runComposeUiTest {
        // Without a keyboard nobody gives the focus to the first element, so the sheet has to ask for it
        openSheet(keyboardInput = false)

        onNode(hasText(title)).assertIsFocused()
    }

    @Test
    fun theFocusDoesNotLeaveTheSheetWhenMovingThroughIt() = runComposeUiTest {
        val probe = openSheet()

        repeat(8) {
            runOnUiThread { probe.focusManager!!.moveFocus(FocusDirection.Next) }
            waitForIdle()
            onNodeWithTag("opener").assertIsNotFocused()
        }
    }

    @Test
    fun theFocusGoesBackToTheElementThatOpenedItWhenItCloses() = runComposeUiTest {
        openSheet()

        onNode(hasContentDescription("Cerrar")).performClick()
        waitForIdle()

        onNodeWithTag("opener").assertIsFocused()
    }

    // --- Closing (FR-25) ---

    @Test
    fun hasAVisibleCloseButtonNamedCerrar() = runComposeUiTest {
        openSheet()

        onNode(hasContentDescription("Cerrar"))
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertWidthIsAtLeast(Sizes.minTouchTarget)
            .assertHeightIsAtLeast(Sizes.minTouchTarget)
    }

    @Test
    fun theCloseButtonClosesTheSheet() = runComposeUiTest {
        val probe = openSheet()

        onNode(hasContentDescription("Cerrar")).performClick()
        waitForIdle()

        assertEquals(1, probe.dismissed)
        onNode(hasText(title)).assertDoesNotExist()
    }

    @Test
    fun theEscapeKeyClosesTheSheet() = runComposeUiTest {
        val probe = openSheet()

        onNode(hasText(title)).performKeyInput { pressKey(Key.Escape) }
        waitForIdle()

        assertEquals(1, probe.dismissed)
        onNode(hasText(title)).assertDoesNotExist()
    }

    @Test
    fun touchingTheContentDoesNotCloseTheSheet() = runComposeUiTest {
        val probe = openSheet()

        onNode(hasText("Posponer 1 día")).performClick()
        waitForIdle()

        assertEquals(0, probe.dismissed)
    }

    @Test
    fun touchingAnEmptyPartOfTheSheetDoesNotCloseIt() = runComposeUiTest {
        val probe = openSheet(extraLines = 0)

        onNodeWithTag("sheet").performTouchInput { click(Offset(width - 5f, height - 5f)) }
        waitForIdle()

        assertEquals(0, probe.dismissed)
        onNode(hasText(title)).assertExists()
    }

    @Test
    fun touchingOutsideTheSheetClosesIt() = runComposeUiTest {
        // A short sheet, so that there is screen left above it
        val probe = openSheet(extraLines = 0)

        onNode(isDialog()).performTouchInput { click(Offset(width / 2f, 10f)) }
        waitForIdle()

        assertEquals(1, probe.dismissed)
        onNode(hasText(title)).assertDoesNotExist()
    }

    // --- Look ---

    private fun lookInMode(dark: Boolean, colors: AppColors) = runComposeUiTest {
        openSheet(dark = dark)
        val sheet = capture("sheet")

        assertNear(colors.sheet, sheet.colorAt(60f, 200f), "sheet fill, dark=$dark")
        // The top corners are rounded, so their very corner is not the color of the sheet
        assertTrue(!sheet.colorAt(1f, 1f).isNear(colors.sheet), "the top-left corner of the sheet must be rounded, dark=$dark")
    }

    @Test
    fun usesTheSheetColorInLightMode() = lookInMode(dark = false, colors = LightColors)

    @Test
    fun usesTheSheetColorInDarkMode() = lookInMode(dark = true, colors = DarkColors)

    // --- Large text ---

    @Test
    fun scrollsInsteadOfCuttingAnythingWithLargeText() = runComposeUiTest {
        openSheet(fontScale = 3f)

        onNodeWithTag("sheet").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        assertNoTextOverflow()
    }

    // --- Motion (FR-22) ---

    private fun colorAfter(reducedMotion: Boolean, millis: Long): androidx.compose.ui.graphics.Color {
        var color = androidx.compose.ui.graphics.Color.Unspecified
        runComposeUiTest {
            openSheet(reducedMotion = reducedMotion, manualClock = true)
            mainClock.advanceTimeBy(millis)
            color = capture("sheet").colorAt(60f, 200f)
        }
        return color
    }

    @Test
    fun fadesInInsteadOfAppearingAllAtOnce() {
        val final = colorAfter(reducedMotion = false, millis = 600)
        val during = colorAfter(reducedMotion = false, millis = 50)

        assertNear(LightColors.sheet, final, "after the fade")
        // The color alone is the same while it fades: what changes is the opacity
        assertTrue(final.alpha > 0.97f, "the sheet must be fully opaque once the fade is over, but has an opacity of ${final.alpha}")
        assertTrue(during.alpha < 0.9f, "the sheet must still be fading after 50 ms, but has an opacity of ${during.alpha}")
    }

    @Test
    fun withReducedMotionItIsFullyVisibleFromTheFirstFrame() {
        val color = colorAfter(reducedMotion = true, millis = 0)

        assertNear(LightColors.sheet, color, "with reduced motion")
        assertTrue(color.alpha > 0.97f, "with reduced motion the sheet must not fade, but has an opacity of ${color.alpha}")
    }
}
