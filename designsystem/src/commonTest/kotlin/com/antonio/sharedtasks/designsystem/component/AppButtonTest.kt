package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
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
import com.antonio.sharedtasks.designsystem.capture
import com.antonio.sharedtasks.designsystem.isNear
import com.antonio.sharedtasks.designsystem.setThemedContent
import com.antonio.sharedtasks.designsystem.theme.AppColors
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.DarkColors
import com.antonio.sharedtasks.designsystem.theme.LightColors
import com.antonio.sharedtasks.designsystem.theme.Sizes
import com.antonio.sharedtasks.designsystem.theme.resolveColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AppButtonTest : ComposeTestBase() {

    private val modes = listOf(false to LightColors, true to DarkColors)
    private val styles = listOf(ButtonStyle.Primary, ButtonStyle.Secondary)

    /** Runs [block] once per color mode, each in its own composition (a test can compose only once). */
    private fun eachMode(block: ComposeUiTest.(dark: Boolean, colors: AppColors) -> Unit) =
        modes.forEach { (dark, colors) -> runComposeUiTest { block(dark, colors) } }

    private fun eachStyle(block: ComposeUiTest.(style: ButtonStyle) -> Unit) = styles.forEach { style -> runComposeUiTest { block(style) } }

    private fun ComposeUiTest.showButton(
        style: ButtonStyle,
        enabled: Boolean = true,
        text: String = "Guardar",
        dark: Boolean = false,
        highContrast: Boolean = false,
        fontScale: Float = 1f,
        width: Dp? = null,
        scrollable: Boolean = false,
        keyboardInput: Boolean = false,
        onClick: () -> Unit = {},
    ) {
        setThemedContent(darkTheme = dark, highContrast = highContrast, fontScale = fontScale, keyboardInput = keyboardInput) {
            Box(Modifier.then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                Box(Modifier.testTag("area").background(AppTheme.colors.background).padding(24.dp)) {
                    AppButton(
                        text = text,
                        onClick = onClick,
                        modifier = Modifier.testTag("button").then(if (width != null) Modifier.width(width) else Modifier),
                        style = style,
                        enabled = enabled,
                    )
                }
            }
        }
        waitForIdle()
    }

    private class Spot(val left: Float, val right: Float, val top: Float, val bottom: Float) {
        val midY get() = (top + bottom) / 2f
    }

    private fun ComposeUiTest.spot(): Spot {
        val b = onNodeWithTag("button").getBoundsInRoot()
        return Spot(b.left.value, b.right.value, b.top.value, b.bottom.value)
    }

    /** The fill of the button, read at the left of its text, away from the rounded corners. */
    private fun ComposeUiTest.fillColor(): Color {
        val s = spot()
        return capture("area").colorAt(s.left + 12f, s.midY)
    }

    private fun ComposeUiTest.textPixels(color: Color): Int {
        val s = spot()
        return capture("area").countNear(color, s.left + 15f, s.right - 15f, s.top + 10f, s.bottom - 10f)
    }

    // --- Primary button ---

    @Test
    fun primaryButtonShowsTheTextInTheActionColors() = eachMode { dark, colors ->
        run {
            showButton(ButtonStyle.Primary, dark = dark)

            assertNear(colors.primary, fillColor(), "primary fill, dark=$dark")
            assertTrue(textPixels(colors.onPrimary) >= 8, "primary text color, dark=$dark")
        }
    }

    @Test
    fun primaryButtonUsesThePressedColorWhilePressed() = eachMode { dark, colors ->
        run {
            showButton(ButtonStyle.Primary, dark = dark)

            onNodeWithTag("button").performTouchInput { down(center) }
            waitForIdle()
            assertNear(colors.primaryPressed, fillColor(), "pressed fill, dark=$dark")

            onNodeWithTag("button").performTouchInput { up() }
            waitForIdle()
            assertNear(colors.primary, fillColor(), "fill after release, dark=$dark")
        }
    }

    @Test
    fun disabledPrimaryButtonUsesTheDisabledColors() = eachMode { dark, colors ->
        run {
            showButton(ButtonStyle.Primary, enabled = false, dark = dark)

            assertNear(colors.border, fillColor(), "disabled fill, dark=$dark")
            assertTrue(textPixels(colors.controlBorder) >= 8, "disabled text color, dark=$dark")
        }
    }

    // --- Secondary button ---

    @Test
    fun secondaryButtonHasASurfaceFillAndASolidBorder() = eachMode { dark, colors ->
        run {
            showButton(ButtonStyle.Secondary, dark = dark)
            val s = spot()
            val area = capture("area")

            assertNear(colors.surface, fillColor(), "secondary fill, dark=$dark")
            assertTrue(textPixels(colors.text) >= 8, "secondary text color, dark=$dark")
            val topEdge = area.rowColors(s.top + 0.5f, s.left + 30f, s.right - 30f)
            assertTrue(topEdge.all { it.isNear(colors.controlBorder) }, "the border must be a solid line, dark=$dark")
        }
    }

    @Test
    fun secondaryButtonUsesTheBorderColorWhilePressed() = eachMode { dark, colors ->
        run {
            showButton(ButtonStyle.Secondary, dark = dark)

            onNodeWithTag("button").performTouchInput { down(center) }
            waitForIdle()

            assertNear(colors.border, fillColor(), "pressed secondary fill, dark=$dark")
            onNodeWithTag("button").performTouchInput { up() }
        }
    }

    @Test
    fun disabledSecondaryButtonHasNoFillAndADashedBorder() = eachMode { dark, colors ->
        run {
            showButton(ButtonStyle.Secondary, enabled = false, dark = dark)
            val s = spot()

            assertNear(colors.background, fillColor(), "disabled secondary has no fill, dark=$dark")
            assertTrue(textPixels(colors.controlBorder) >= 8, "disabled text color, dark=$dark")
            val topEdge = capture("area").rowColors(s.top + 0.5f, s.left + 30f, s.right - 30f)
            assertTrue(topEdge.any { it.isNear(colors.controlBorder) }, "the dashed border has dashes, dark=$dark")
            assertTrue(topEdge.any { it.isNear(colors.background) }, "the dashed border has gaps, dark=$dark")
        }
    }

    @Test
    fun highContrastDarkensTheSecondaryBorder() = runComposeUiTest {
        showButton(ButtonStyle.Secondary, highContrast = true)
        val s = spot()
        val topEdge = capture("area").rowColors(s.top + 0.5f, s.left + 30f, s.right - 30f)

        val border = resolveColors(darkTheme = false, highContrast = true).controlBorder
        assertTrue(topEdge.all { it.isNear(border) }, "the border must use the high contrast color")
    }

    // --- Both ---

    @Test
    fun showsAFocusRingWhenFocused() = eachStyle { style ->
        run {
            showButton(style, keyboardInput = true)
            val s = spot()
            assertNear(LightColors.background, capture("area").colorAt(s.left - 3.5f, s.midY), "no ring before focus, $style")

            onNodeWithTag("button").requestFocus()
            waitForIdle()

            onNodeWithTag("button").assertIsFocused()
            assertNear(LightColors.primary, capture("area").colorAt(s.left - 3.5f, s.midY), "focus ring, $style")
        }
    }

    @Test
    fun isAButtonThatShowsItsText() = eachStyle { style ->
        run {
            showButton(style)

            onNodeWithTag("button")
                .assertTextEquals("Guardar")
                .assertHasClickAction()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .assertIsEnabled()
        }
    }

    @Test
    fun clicksReachTheCaller() = runComposeUiTest {
        var clicks = 0
        showButton(ButtonStyle.Primary) { clicks++ }

        onNodeWithTag("button").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun aDisabledButtonIsReportedAsDisabledAndDoesNotReactToClicks() = runComposeUiTest {
        var clicks = 0
        showButton(ButtonStyle.Primary, enabled = false) { clicks++ }

        onNodeWithTag("button").assertIsNotEnabled().performClick()

        assertEquals(0, clicks)
    }

    @Test
    fun hasAtLeastTheMinimumTouchTargetEvenWithAShortText() = eachStyle { style ->
        run {
            showButton(style, text = "Ok")

            onNodeWithTag("button")
                .assertWidthIsAtLeast(Sizes.minTouchTarget)
                .assertHeightIsAtLeast(Sizes.minTouchTarget)
        }
    }

    @Test
    fun hasTheShapeOfAPill() = eachStyle { style ->
        showButton(style)
        val s = spot()
        val area = capture("area")

        // 5 dp in from the corner is outside a pill (its corners are half the height) but inside
        // a rectangle with ordinary rounded corners, and the side of the pill is filled.
        assertNear(LightColors.background, area.colorAt(s.left + 5f, s.top + 5f), "corner of the button, $style")
        assertTrue(!area.colorAt(s.left + 12f, s.midY).isNear(LightColors.background), "side of the button, $style")
    }

    @Test
    fun hasTheMinimumHeightOfItsStyle() = eachStyle { style ->
        showButton(style)

        val minimum = if (style == ButtonStyle.Primary) Sizes.primaryButtonHeight else Sizes.secondaryButtonHeight
        onNodeWithTag("button").assertHeightIsAtLeast(minimum)
    }

    private val longText = "Guardar la tarea y avisar a mi pareja"

    private fun heightAtScale(fontScale: Float): Dp {
        var height = 0.dp
        runComposeUiTest {
            showButton(ButtonStyle.Primary, text = longText, width = 200.dp, fontScale = fontScale, scrollable = true)
            height = onNodeWithTag("button").getBoundsInRoot().height
            assertNoTextOverflow()
        }
        return height
    }

    @Test
    fun growsWithTheTextInsteadOfHavingAFixedHeight() {
        val normal = heightAtScale(1f)

        listOf(2f, 3f).forEach { scale ->
            assertTrue(heightAtScale(scale) > normal, "the button must grow with a text scale of $scale")
        }
    }
}
