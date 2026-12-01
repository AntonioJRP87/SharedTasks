package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import com.antonio.sharedtasks.designsystem.assertNear
import com.antonio.sharedtasks.designsystem.boundsOf
import com.antonio.sharedtasks.designsystem.capture
import com.antonio.sharedtasks.designsystem.isNear
import com.antonio.sharedtasks.designsystem.setThemedContent
import com.antonio.sharedtasks.designsystem.theme.AppColors
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.DarkColors
import com.antonio.sharedtasks.designsystem.theme.LightColors
import com.antonio.sharedtasks.designsystem.theme.Sizes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The switch is a 52 x 32 dp track centered in a touch target of at least 48 dp. The thumb sits in
 * one of two slots: centered 16 dp from the left of the track when off, 36 dp when on.
 */
@OptIn(ExperimentalTestApi::class)
class AppSwitchTest : ComposeTestBase() {

    private val modes = listOf(false to LightColors, true to DarkColors)

    private fun eachMode(block: ComposeUiTest.(dark: Boolean, colors: AppColors) -> Unit) =
        modes.forEach { (dark, colors) -> runComposeUiTest { block(dark, colors) } }

    private fun ComposeUiTest.showSwitch(
        checked: Boolean,
        enabled: Boolean = true,
        dark: Boolean = false,
        reducedMotion: Boolean = false,
        keyboardInput: Boolean = false,
        onChange: (Boolean) -> Unit = {},
    ) {
        setThemedContent(darkTheme = dark, reducedMotion = reducedMotion, keyboardInput = keyboardInput) {
            Box(Modifier.testTag("area").background(AppTheme.colors.background).padding(24.dp)) {
                AppSwitch(checked, onChange, Modifier.testTag("switch"), enabled)
            }
        }
        waitForIdle()
    }

    private class Track(val left: Float, val midY: Float) {
        fun at(xFromLeft: Float) = xFromLeft + left
    }

    private fun ComposeUiTest.track(): Track = boundsOf("switch").let { Track(it.left, it.midY) }

    @Test
    fun anOnSwitchHasAPrimaryTrackAndALightThumbOnTheRight() = eachMode { dark, colors ->
        showSwitch(checked = true, dark = dark)
        val t = track()
        val area = capture("area")

        assertNear(colors.primary, area.colorAt(t.at(5f), t.midY), "on track, dark=$dark")
        // 27 dp is inside the thumb but left of its check mark
        assertNear(colors.onPrimary, area.colorAt(t.at(27f), t.midY), "on thumb, dark=$dark")
    }

    @Test
    fun anOnSwitchShowsAMarkInsideItsThumb() = eachMode { dark, colors ->
        showSwitch(checked = true, dark = dark)
        val t = track()

        val mark = capture("area").countNear(colors.primary, t.at(30f), t.at(42f), t.midY - 6f, t.midY + 6f)

        assertTrue(mark >= 5, "the on switch must show a mark inside the thumb, dark=$dark")
    }

    @Test
    fun anOffSwitchHasASurfaceTrackAnOutlineAndADarkThumbOnTheLeft() = eachMode { dark, colors ->
        showSwitch(checked = false, dark = dark)
        val t = track()
        val area = capture("area")

        assertNear(colors.switchOff, area.colorAt(t.at(16f), t.midY), "off thumb, dark=$dark")
        assertNear(colors.surface, area.colorAt(t.at(42f), t.midY), "off track, dark=$dark")
        assertNear(colors.switchOff, area.colorAt(t.at(26f), t.midY - 15.5f), "off outline, dark=$dark")
    }

    @Test
    fun anOffSwitchHasNoMark() = runComposeUiTest {
        showSwitch(checked = false)
        val t = track()

        val mark = capture("area").countNear(LightColors.primary, t.at(8f), t.at(26f), t.midY - 6f, t.midY + 6f)

        assertEquals(0, mark)
    }

    @Test
    fun aDisabledOffSwitchHasADashedOutline() = runComposeUiTest {
        showSwitch(checked = false, enabled = false)
        val t = track()

        val edge = capture("area").rowColors(t.midY - 15.5f, t.at(20f), t.at(32f))

        assertTrue(edge.any { it.isNear(LightColors.controlBorder) }, "the dashed outline has dashes")
        assertTrue(edge.any { it.isNear(LightColors.background) }, "the dashed outline has gaps")
    }

    @Test
    fun aDisabledOnSwitchIsFilledWithTheBorderColor() = runComposeUiTest {
        showSwitch(checked = true, enabled = false)
        val t = track()

        assertNear(LightColors.border, capture("area").colorAt(t.at(5f), t.midY), "disabled on track")
    }

    @Test
    fun showsAFocusRingAroundTheTrackWhenFocused() = runComposeUiTest {
        showSwitch(checked = false, keyboardInput = true)
        val t = track()
        assertNear(LightColors.background, capture("area").colorAt(t.at(0f) - 3.5f, t.midY), "no ring before focus")

        onNodeWithTag("switch").requestFocus()
        waitForIdle()

        assertNear(LightColors.primary, capture("area").colorAt(t.at(0f) - 3.5f, t.midY), "focus ring")
    }

    @Test
    fun isASwitchThatReportsItsState() = runComposeUiTest {
        showSwitch(checked = true)
        onNodeWithTag("switch")
            .assertIsOn()
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
    }

    @Test
    fun anOffSwitchReportsThatItIsOff() = runComposeUiTest {
        showSwitch(checked = false)

        onNodeWithTag("switch").assertIsOff()
    }

    @Test
    fun clickingAsksForTheOppositeState() = runComposeUiTest {
        var requested: Boolean? = null
        showSwitch(checked = false) { requested = it }

        onNodeWithTag("switch").performClick()

        assertEquals(true, requested)
    }

    @Test
    fun aDisabledSwitchIsReportedAsDisabledAndDoesNotReactToClicks() = runComposeUiTest {
        var requested: Boolean? = null
        showSwitch(checked = false, enabled = false) { requested = it }

        onNodeWithTag("switch").assertIsNotEnabled().performClick()

        assertEquals(null, requested)
    }

    @Test
    fun hasAtLeastTheMinimumTouchTarget() = runComposeUiTest {
        showSwitch(checked = false)

        onNodeWithTag("switch").assertWidthIsAtLeast(Sizes.minTouchTarget).assertHeightIsAtLeast(Sizes.minTouchTarget)
    }

    // --- Movement ---

    /** Where the light thumb is, in dp from the left of the track, or null if it is not found. */
    private fun ComposeUiTest.thumbPosition(): Float? {
        val t = track()
        return capture("area").centroidX(LightColors.onPrimary, t.at(2f), t.at(50f), t.midY - 10f, t.midY + 10f)?.minus(t.left)
    }

    private fun ComposeUiTest.toggleOnAndAdvance(reducedMotion: Boolean, millis: Long): Float? {
        mainClock.autoAdvance = false
        setThemedContent(reducedMotion = reducedMotion) {
            Box(Modifier.testTag("area").background(AppTheme.colors.background).padding(24.dp)) {
                var checked by remember { mutableStateOf(false) }
                AppSwitch(checked, { checked = it }, Modifier.testTag("switch"))
            }
        }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("switch").performClick()
        mainClock.advanceTimeBy(millis)
        return thumbPosition()
    }

    @Test
    fun theThumbIsStillMovingAfter100MillisecondsAndHasArrivedAfter300() {
        var during: Float? = null
        var after: Float? = null
        runComposeUiTest { during = toggleOnAndAdvance(reducedMotion = false, millis = 100) }
        runComposeUiTest { after = toggleOnAndAdvance(reducedMotion = false, millis = 300) }

        assertNotNull(during)
        assertNotNull(after)
        assertTrue(during!! > 17f && during!! < 34f, "the thumb should be on its way, but was at $during")
        assertTrue(after!! in 34f..38f, "the thumb should have arrived at 36 dp, but was at $after")
    }

    @Test
    fun withReducedMotionTheThumbJumpsToItsPlace() {
        var position: Float? = null
        runComposeUiTest { position = toggleOnAndAdvance(reducedMotion = true, millis = 32) }

        assertNotNull(position)
        assertTrue(position!! in 34f..38f, "the thumb should be at 36 dp right away, but was at $position")
    }
}
