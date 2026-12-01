package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.up
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import com.antonio.sharedtasks.designsystem.assertNear
import com.antonio.sharedtasks.designsystem.assertNoTextOverflow
import com.antonio.sharedtasks.designsystem.boundsOf
import com.antonio.sharedtasks.designsystem.capture
import com.antonio.sharedtasks.designsystem.isNear
import com.antonio.sharedtasks.designsystem.setThemedContent
import com.antonio.sharedtasks.designsystem.theme.AppColors
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.DarkColors
import com.antonio.sharedtasks.designsystem.theme.LightColors
import com.antonio.sharedtasks.designsystem.theme.Sizes
import com.antonio.sharedtasks.designsystem.theme.contrastRatio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class UndoSnackbarTest : ComposeTestBase() {

    private val text = "Pospuesta al 22 nov."

    private class Undos {
        var count = 0
    }

    /** Shows the host with a paused clock, so that the tests decide how much time goes by. */
    private fun ComposeUiTest.showHost(
        state: UndoMessageState,
        dark: Boolean = false,
        fontScale: Float = 1f,
        reducedMotion: Boolean = false,
        keyboardInput: Boolean = false,
        scrollable: Boolean = false,
        recommendedTimeout: Long? = null,
        onFocusManager: (FocusManager) -> Unit = {},
    ) {
        mainClock.autoAdvance = false
        setThemedContent(
            darkTheme = dark,
            fontScale = fontScale,
            reducedMotion = reducedMotion,
            keyboardInput = keyboardInput,
        ) {
            onFocusManager(LocalFocusManager.current)
            Box(Modifier.then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                Box(Modifier.testTag("area").background(AppTheme.colors.background).padding(24.dp).width(328.dp)) {
                    if (recommendedTimeout == null) {
                        UndoSnackbarHost(state, Modifier.testTag("host"))
                    } else {
                        val manager = object : AccessibilityManager {
                            override fun calculateRecommendedTimeoutMillis(
                                originalTimeoutMillis: Long,
                                containsIcons: Boolean,
                                containsText: Boolean,
                                containsControls: Boolean,
                            ): Long = recommendedTimeout
                        }
                        CompositionLocalProvider(LocalAccessibilityManager provides manager) {
                            UndoSnackbarHost(state, Modifier.testTag("host"))
                        }
                    }
                }
            }
        }
        mainClock.advanceTimeByFrame()
    }

    private fun ComposeUiTest.show(state: UndoMessageState, message: UndoMessage) {
        // State written from a test is only noticed by the composition once the apply notification is sent
        runOnUiThread {
            state.show(message)
            Snapshot.sendApplyNotifications()
        }
        mainClock.advanceTimeByFrame()
    }

    private fun message(text: String = this.text, undos: Undos = Undos()) = UndoMessage(text) { undos.count++ }

    private fun ComposeUiTest.exists(text: String): Boolean =
        onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    // --- Content and look ---

    @Test
    fun showsTheMessageAndAnUndoButton() = runComposeUiTest {
        val state = UndoMessageState()
        showHost(state)

        show(state, message())
        mainClock.advanceTimeBy(300)

        onNodeWithText(text).assertExists()
        onNodeWithText("Deshacer")
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }

    @Test
    fun showsNothingWhileThereIsNoMessage() = runComposeUiTest {
        showHost(UndoMessageState())
        mainClock.advanceTimeBy(300)

        onNodeWithText("Deshacer").assertDoesNotExist()
    }

    private fun lookInMode(dark: Boolean, colors: AppColors) = runComposeUiTest {
        val state = UndoMessageState()
        showHost(state, dark = dark)
        show(state, message())
        mainClock.advanceTimeBy(400)
        val host = boundsOf("host")
        val area = capture("area")

        assertNear(colors.snackbar.container, area.colorAt(host.left + 8f, host.midY), "bar fill, dark=$dark")
        val messagePixels = area.countNear(colors.snackbar.text, host.left + 16f, host.right - 120f, host.midY - 8f, host.midY + 8f)
        assertTrue(messagePixels >= 8, "message text color, dark=$dark")
        val actionPixels = area.countNear(colors.snackbarAction, host.right - 100f, host.right - 16f, host.midY - 8f, host.midY + 8f)
        assertTrue(actionPixels >= 8, "undo text color, dark=$dark")
    }

    @Test
    fun usesTheSnackbarColorsInLightMode() = lookInMode(dark = false, colors = LightColors)

    @Test
    fun usesTheSnackbarColorsInDarkMode() = lookInMode(dark = true, colors = DarkColors)

    // --- Time ---

    @Test
    fun staysVisibleForAtLeastTenSecondsAndThenDisappears() = runComposeUiTest {
        val state = UndoMessageState()
        showHost(state)
        show(state, message())

        mainClock.advanceTimeBy(9_900)
        assertTrue(exists(text), "the message must still be there after 9.9 s")

        mainClock.advanceTimeBy(700)
        assertTrue(!exists(text), "the message must be gone shortly after 10 s")
    }

    @Test
    fun staysLongerWhenTheSystemRecommendsALongerTime() = runComposeUiTest {
        val state = UndoMessageState()
        showHost(state, recommendedTimeout = 20_000)
        show(state, message())

        mainClock.advanceTimeBy(19_900)
        assertTrue(exists(text), "the message must stay for the time the system recommends")

        mainClock.advanceTimeBy(700)
        assertTrue(!exists(text), "the message must close after the recommended time")
    }

    @Test
    fun neverStaysLessThanTenSecondsEvenIfTheSystemRecommendsLess() = runComposeUiTest {
        val state = UndoMessageState()
        showHost(state, recommendedTimeout = 3_000)
        show(state, message())

        mainClock.advanceTimeBy(9_900)

        assertTrue(exists(text), "the message must stay at least 10 seconds")
    }

    @Test
    fun isNotClosedWhileTheUndoButtonHasFocus() = runComposeUiTest {
        val state = UndoMessageState()
        var focus: FocusManager? = null
        showHost(state, keyboardInput = true) { focus = it }
        show(state, message())
        mainClock.advanceTimeBy(300)

        onNodeWithText("Deshacer").requestFocus()
        mainClock.advanceTimeByFrame()
        onNodeWithText("Deshacer").assertIsFocused()
        mainClock.advanceTimeBy(30_000)
        assertTrue(exists(text), "the message must stay while it has the focus")

        runOnUiThread { focus!!.clearFocus() }
        mainClock.advanceTimeBy(10_700)
        assertTrue(!exists(text), "the message must close once the focus leaves it")
    }

    @Test
    fun isNotClosedWhileItIsBeingPressed() = runComposeUiTest {
        val state = UndoMessageState()
        showHost(state)
        show(state, message())
        mainClock.advanceTimeBy(300)

        onNodeWithText("Deshacer").performTouchInput { down(center) }
        mainClock.advanceTimeBy(30_000)
        assertTrue(exists(text), "the message must stay while it is pressed")

        onNodeWithText("Deshacer").performTouchInput {
            // Leaving the button before lifting the finger ends the press without a click
            moveTo(Offset(-200f, -200f))
            up()
        }
        mainClock.advanceTimeBy(10_700)
        assertTrue(!exists(text), "the message must close once the press ends")
    }

    // --- Actions and replacing ---

    @Test
    fun undoRunsTheActionOnceAndHidesTheMessage() = runComposeUiTest {
        val state = UndoMessageState()
        val undos = Undos()
        showHost(state)
        show(state, message(undos = undos))
        mainClock.advanceTimeBy(300)

        onNodeWithText("Deshacer").performClick()
        mainClock.advanceTimeBy(500)

        assertEquals(1, undos.count)
        assertTrue(!exists(text), "the message must disappear after undoing")
    }

    @Test
    fun aSecondMessageReplacesTheFirstAndOnlyItsUndoIsOffered() = runComposeUiTest {
        val state = UndoMessageState()
        val firstUndos = Undos()
        val secondUndos = Undos()
        showHost(state)
        show(state, message("Pospuesta al 22 nov.", firstUndos))
        mainClock.advanceTimeBy(300)

        show(state, message("Reasignada a ambos.", secondUndos))
        mainClock.advanceTimeBy(500)
        assertTrue(!exists("Pospuesta al 22 nov."), "the first message must be gone")
        assertTrue(exists("Reasignada a ambos."), "the second message must be shown")

        onNodeWithText("Deshacer").performClick()

        assertEquals(0, firstUndos.count)
        assertEquals(1, secondUndos.count)
    }

    @Test
    fun theSecondMessageGetsItsOwnTenSeconds() = runComposeUiTest {
        val state = UndoMessageState()
        showHost(state)
        show(state, message("Pospuesta al 22 nov."))
        mainClock.advanceTimeBy(6_000)

        show(state, message("Reasignada a ambos."))
        // 9.9 s after the second one, but 15.9 s after the first one
        mainClock.advanceTimeBy(9_900)

        assertTrue(exists("Reasignada a ambos."), "the second message must keep its own time")
    }

    // --- Accessibility ---

    @Test
    fun announcesTheMessageAndHowToUndoItPolitely() = runComposeUiTest {
        val state = UndoMessageState()
        showHost(state)
        show(state, message())
        mainClock.advanceTimeBy(300)

        onNodeWithText(text)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("$text Puedes deshacerlo.")))
    }

    @Test
    fun theUndoButtonHasAtLeastTheMinimumTouchTarget() = runComposeUiTest {
        val state = UndoMessageState()
        showHost(state)
        show(state, message())
        mainClock.advanceTimeBy(300)

        onNodeWithText("Deshacer").assertHeightIsAtLeast(Sizes.minTouchTarget)
    }

    @Test
    fun theFocusRingOfTheUndoButtonIsVisibleOnTheDarkBar() = runComposeUiTest {
        val state = UndoMessageState()
        showHost(state, keyboardInput = true)
        show(state, message())
        mainClock.advanceTimeBy(300)
        val action = onNodeWithText("Deshacer").getBoundsInRoot()
        val x = action.left.value - 3.5f
        val y = (action.top.value + action.bottom.value) / 2f
        assertNear(LightColors.snackbar.container, capture("area").colorAt(x, y), "no ring before focus")

        onNodeWithText("Deshacer").requestFocus()
        mainClock.advanceTimeByFrame()

        assertNear(LightColors.snackbarAction, capture("area").colorAt(x, y), "focus ring")
    }

    @Test
    fun theFocusRingContrastsWithTheBarInBothModes() {
        listOf(LightColors, DarkColors).forEach { colors ->
            val ratio = contrastRatio(colors.snackbarAction, colors.snackbar.container)
            assertTrue(ratio >= 3.0, "the focus ring on the bar needs 3:1, but has $ratio:1")
        }
    }

    // --- Motion ---

    private fun fillAfter(reducedMotion: Boolean, millis: Long): Color {
        var color = Color.Unspecified
        runComposeUiTest {
            val state = UndoMessageState()
            showHost(state, reducedMotion = reducedMotion)
            show(state, message())
            mainClock.advanceTimeBy(millis)
            val host = boundsOf("host")
            color = capture("area").colorAt(host.left + 8f, host.midY)
        }
        return color
    }

    @Test
    fun fadesInInsteadOfAppearingAllAtOnce() {
        val final = fillAfter(reducedMotion = false, millis = 400)
        val during = fillAfter(reducedMotion = false, millis = 50)

        assertNear(LightColors.snackbar.container, final, "after the fade")
        assertTrue(!during.isNear(final), "the bar must still be fading after 50 ms, but is already $during")
    }

    @Test
    fun withReducedMotionItAppearsAtOnce() {
        val color = fillAfter(reducedMotion = true, millis = 32)

        assertNear(LightColors.snackbar.container, color, "with reduced motion")
    }

    // --- Large text ---

    private fun heightAtScale(fontScale: Float): Dp {
        var height = 0.dp
        runComposeUiTest {
            val state = UndoMessageState()
            showHost(state, fontScale = fontScale, scrollable = true)
            show(state, message("Reasignada a Marta y avisada por correo."))
            mainClock.advanceTimeBy(400)
            height = onNodeWithTag("host").getBoundsInRoot().height
            assertNoTextOverflow()
        }
        return height
    }

    @Test
    fun growsWithLargeTextWithoutCuttingAnything() {
        val normal = heightAtScale(1f)

        listOf(2f, 3f).forEach { scale ->
            assertTrue(heightAtScale(scale) > normal, "the message must grow with a text scale of $scale")
        }
    }
}
