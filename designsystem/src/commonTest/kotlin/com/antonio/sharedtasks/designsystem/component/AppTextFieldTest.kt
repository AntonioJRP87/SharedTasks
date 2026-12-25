package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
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
class AppTextFieldTest : ComposeTestBase() {

    private val modes = listOf(false to LightColors, true to DarkColors)

    private fun eachMode(block: ComposeUiTest.(dark: Boolean, colors: AppColors) -> Unit) =
        modes.forEach { (dark, colors) -> runComposeUiTest { block(dark, colors) } }

    private val label = "Fecha límite"
    private fun fieldMatcher() = hasContentDescription(label)

    private val helper = "Formato: día/mes/año"
    private val error = "Esa fecha ya ha pasado. Elige hoy o un día posterior."

    private fun ComposeUiTest.showField(
        value: String = "12/11/2025",
        helper: String? = null,
        error: String? = null,
        enabled: Boolean = true,
        dark: Boolean = false,
        highContrast: Boolean = false,
        fontScale: Float = 1f,
        keyboardInput: Boolean = false,
        onValueChange: (String) -> Unit = {},
    ) {
        setThemedContent(darkTheme = dark, highContrast = highContrast, fontScale = fontScale, keyboardInput = keyboardInput) {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                Box(Modifier.testTag("area").background(AppTheme.colors.background).padding(24.dp).width(348.dp)) {
                    var text by remember { mutableStateOf(value) }
                    AppTextField(
                        label = label,
                        value = text,
                        onValueChange = {
                            text = it
                            onValueChange(it)
                        },
                        helper = helper,
                        error = error,
                        enabled = enabled,
                    )
                }
            }
        }
        waitForIdle()
    }

    /** The box of the field: where the border is drawn, without the label or the messages. */
    private class Box2(val left: Float, val right: Float, val top: Float, val bottom: Float) {
        val midY get() = (top + bottom) / 2f
    }

    private fun ComposeUiTest.fieldBox(): Box2 {
        val b = onNode(fieldMatcher()).getBoundsInRoot()
        return Box2(b.left.value, b.right.value, b.top.value, b.bottom.value)
    }

    private fun ComposeUiTest.textPixels(color: Color): Int {
        val b = fieldBox()
        return capture("area").countNear(color, b.left + 12f, b.right - 12f, b.midY - 8f, b.midY + 8f)
    }

    // --- Content ---

    @Test
    fun theLabelIsAlwaysVisibleAboveTheField() = runComposeUiTest {
        showField(value = "")

        val labelBounds = onNodeWithText(label).getBoundsInRoot()
        assertTrue(labelBounds.bottom <= onNode(fieldMatcher()).getBoundsInRoot().top, "the label must be above the field")
    }

    @Test
    fun showsTheValueAndLetsThePersonChangeIt() = runComposeUiTest {
        var typed = ""
        showField(value = "12/11") { typed = it }
        onNode(fieldMatcher()).assertTextEquals("12/11")

        onNode(fieldMatcher()).performTextReplacement("12/11/2025")

        assertEquals("12/11/2025", typed)
        onNode(fieldMatcher()).assertTextEquals("12/11/2025")
    }

    // --- Look of each state ---

    @Test
    fun aNormalFieldHasASurfaceFillABorderAndTheTextColor() = eachMode { dark, colors ->
        showField(dark = dark)
        val b = fieldBox()
        val area = capture("area")

        assertNear(colors.surface, area.colorAt(b.left + 6f, b.midY), "fill, dark=$dark")
        assertNear(colors.controlBorder, area.colorAt(b.left + 0.5f, b.midY), "border, dark=$dark")
        assertTrue(textPixels(colors.text) >= 8, "text color, dark=$dark")
        val topEdge = area.rowColors(b.top + 0.5f, b.left + 20f, b.right - 20f)
        assertTrue(topEdge.all { it.isNear(colors.controlBorder) }, "the border of an enabled field must be a solid line, dark=$dark")
    }

    @Test
    fun highContrastDarkensTheBorder() = runComposeUiTest {
        showField(highContrast = true)
        val b = fieldBox()

        val border = resolveColors(darkTheme = false, highContrast = true).controlBorder
        assertNear(border, capture("area").colorAt(b.left + 0.5f, b.midY), "border in high contrast")
    }

    @Test
    fun anErrorShowsARedBorderAnIconAndTheMessage() = eachMode { dark, colors ->
        showField(error = error, dark = dark)
        val b = fieldBox()
        val area = capture("area")

        assertNear(colors.destructive, area.colorAt(b.left + 0.5f, b.midY), "error border, dark=$dark")
        assertNear(colors.destructive, area.colorAt(b.left + 1.5f, b.midY), "the error border is 2 dp wide, dark=$dark")
        onNodeWithText(error).assertExists()
        val text = onNodeWithText(error).getBoundsInRoot()
        val icon = area.countNear(colors.overdue.text, text.left.value - 24f, text.left.value - 3f, text.top.value, text.top.value + 20f)
        assertTrue(icon >= 10, "the error must come with an icon, not only with color, dark=$dark")
    }

    @Test
    fun theErrorMessageUsesTheErrorTextColor() = eachMode { dark, colors ->
        showField(error = error, dark = dark)
        val text = onNodeWithText(error).getBoundsInRoot()

        val pixels = capture("area").countNear(colors.overdue.text, text.left.value, text.right.value, text.top.value, text.bottom.value)

        assertTrue(pixels >= 8, "error text color, dark=$dark")
    }

    @Test
    fun aDisabledFieldHasNoFillADashedBorderAndMutedText() = eachMode { dark, colors ->
        showField(enabled = false, helper = "Necesita conexión.", dark = dark)
        val b = fieldBox()
        val area = capture("area")

        assertNear(colors.background, area.colorAt(b.left + 6f, b.midY), "no fill, dark=$dark")
        val topEdge = area.rowColors(b.top + 0.5f, b.left + 20f, b.right - 20f)
        assertTrue(topEdge.any { it.isNear(colors.controlBorder) }, "the dashed border has dashes, dark=$dark")
        assertTrue(topEdge.any { it.isNear(colors.background) }, "the dashed border has gaps, dark=$dark")
        assertTrue(textPixels(colors.controlBorder) >= 8, "disabled text color, dark=$dark")
        // The soft edges of normal text are also gray, so the normal text color must be absent
        assertEquals(0, textPixels(colors.text), "the text of a disabled field must not use the normal text color, dark=$dark")
        onNode(fieldMatcher()).assertIsNotEnabled()
        onNodeWithText("Necesita conexión.").assertExists()
    }

    @Test
    fun showsAFocusRingAroundTheFieldWhenFocused() = runComposeUiTest {
        showField(keyboardInput = true)
        val b = fieldBox()
        assertNear(LightColors.background, capture("area").colorAt(b.left - 3.5f, b.midY), "no ring before focus")

        onNode(fieldMatcher()).requestFocus()
        waitForIdle()

        assertNear(LightColors.primary, capture("area").colorAt(b.left - 3.5f, b.midY), "focus ring")
    }

    // --- Help and error ---

    @Test
    fun theHelpComesBeforeTheErrorBelowTheField() = runComposeUiTest {
        showField(helper = helper, error = error)

        val field = onNode(fieldMatcher()).getBoundsInRoot()
        val help = onNodeWithText(helper).getBoundsInRoot()
        val problem = onNodeWithText(error).getBoundsInRoot()
        assertTrue(help.top >= field.bottom, "the help goes below the field")
        assertTrue(problem.top >= help.bottom, "the error goes below the help")
    }

    // --- Semantics ---

    @Test
    fun theLabelIsTheNameOfTheField() = runComposeUiTest {
        showField()

        onNode(fieldMatcher())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(label)))
    }

    @Test
    fun theErrorIsPartOfTheSemanticsOfTheField() = runComposeUiTest {
        showField(error = error)

        onNode(fieldMatcher()).assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, error))
    }

    @Test
    fun aFieldWithoutAnErrorHasNoErrorSemantics() = runComposeUiTest {
        showField()

        onNode(fieldMatcher()).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
    }

    @Test
    fun theHelpIsReadAsADescriptionOfTheField() = runComposeUiTest {
        showField(helper = helper)

        onNode(fieldMatcher()).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, helper))
    }

    // --- Size ---

    @Test
    fun theFieldIsAtLeastAsTallAsAFieldAndATouchTarget() = runComposeUiTest {
        showField()

        onNode(fieldMatcher())
            .assertHeightIsAtLeast(Sizes.fieldHeight)
            .assertHeightIsAtLeast(Sizes.minTouchTarget)
    }

    private fun heightAtScale(fontScale: Float): Dp {
        var height = 0.dp
        runComposeUiTest {
            showField(helper = helper, error = error, fontScale = fontScale)
            height = onNodeWithText(label).getBoundsInRoot().let { top ->
                onNodeWithText(error).getBoundsInRoot().bottom - top.top
            }
            assertNoTextOverflow()
        }
        return height
    }

    @Test
    fun growsWithLargeTextWithoutCuttingAnything() {
        val normal = heightAtScale(1f)

        listOf(2f, 3f).forEach { scale ->
            assertTrue(heightAtScale(scale) > normal, "the field must grow with a text scale of $scale")
        }
    }
}
