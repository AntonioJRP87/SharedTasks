package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import com.antonio.sharedtasks.designsystem.assertNear
import com.antonio.sharedtasks.designsystem.assertNoTextOverflow
import com.antonio.sharedtasks.designsystem.boundsOf
import com.antonio.sharedtasks.designsystem.capture
import com.antonio.sharedtasks.designsystem.setThemedContent
import com.antonio.sharedtasks.designsystem.theme.AppColors
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.DarkColors
import com.antonio.sharedtasks.designsystem.theme.LightColors
import com.antonio.sharedtasks.designsystem.theme.StatusColors
import sharedtasks.designsystem.generated.resources.Res
import sharedtasks.designsystem.generated.resources.ic_check
import sharedtasks.designsystem.generated.resources.ic_error_outline
import sharedtasks.designsystem.generated.resources.ic_schedule
import sharedtasks.designsystem.generated.resources.ic_update
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class StatusLabelTest : ComposeTestBase() {

    private val modes = listOf(false to LightColors, true to DarkColors)

    private val texts = mapOf(
        StatusKind.Pending to "Pendiente",
        StatusKind.Postponed to "Pospuesta",
        StatusKind.Overdue to "Vencida",
        StatusKind.Done to "Hecha",
    )

    private fun StatusKind.colorsIn(colors: AppColors): StatusColors = when (this) {
        StatusKind.Pending -> colors.pending
        StatusKind.Postponed -> colors.postponed
        StatusKind.Overdue -> colors.overdue
        StatusKind.Done -> colors.done
    }

    /** One composition per case: a test can compose only once. */
    private fun eachCase(block: ComposeUiTest.(kind: StatusKind, dark: Boolean, colors: AppColors) -> Unit) = StatusKind.entries.forEach { kind ->
        modes.forEach { (dark, colors) -> runComposeUiTest { block(kind, dark, colors) } }
    }

    private fun ComposeUiTest.showLabel(
        kind: StatusKind,
        dark: Boolean = false,
        text: String = texts.getValue(kind),
        width: Dp? = null,
        fontScale: Float = 1f,
    ) {
        setThemedContent(darkTheme = dark, fontScale = fontScale) {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                Box(Modifier.testTag("area").background(AppTheme.colors.background).padding(24.dp)) {
                    StatusLabel(kind, text, Modifier.testTag("label").then(if (width != null) Modifier.width(width) else Modifier))
                }
            }
        }
        waitForIdle()
    }

    @Test
    fun everyStateUsesItsOwnColorsForTheFillAndTheText() = eachCase { kind, dark, colors ->
        showLabel(kind, dark)
        val b = boundsOf("label")
        val area = capture("area")
        val tokens = kind.colorsIn(colors)

        assertNear(tokens.container, area.colorAt(b.left + 6f, b.midY), "fill of $kind, dark=$dark")
        val text = onNodeWithText(texts.getValue(kind)).getBoundsInRoot()
        val textPixels = area.countNear(tokens.text, text.left.value, text.right.value, b.midY - 8f, b.midY + 8f)
        assertTrue(textPixels >= 8, "text color of $kind, dark=$dark")
    }

    @Test
    fun everyStateShowsAnIconBeforeTheText() = eachCase { kind, dark, colors ->
        showLabel(kind, dark)
        val b = boundsOf("label")

        // Thin icons such as the check have few pixels of the exact color, so count what is not the fill
        val iconPixels = capture("area").countNotNear(kind.colorsIn(colors).container, b.left + 12f, b.left + 28f, b.midY - 8f, b.midY + 8f)

        assertTrue(iconPixels >= 8, "the $kind label must show an icon, not only color, dark=$dark")
        // The icon blends the color of its state with the fill, so it can never reach the main text color
        val mainTextPixels = capture("area").countNear(colors.text, b.left + 12f, b.left + 28f, b.midY - 8f, b.midY + 8f)
        assertEquals(0, mainTextPixels, "the icon of $kind must use the color of its state, dark=$dark")
    }

    @Test
    fun theTextStartsAfterThePaddingTheIconAndTheGap() = runComposeUiTest {
        showLabel(StatusKind.Pending)

        // 12 dp of padding + 16 dp of icon + 4 dp between the icon and the text
        val offset = onNodeWithText("Pendiente").getBoundsInRoot().left.value - boundsOf("label").left
        assertEquals(32f, offset, 1f)
    }

    @Test
    fun eachStateHasItsOwnIcon() {
        assertEquals(Res.drawable.ic_schedule, statusIcon(StatusKind.Pending))
        assertEquals(Res.drawable.ic_update, statusIcon(StatusKind.Postponed))
        assertEquals(Res.drawable.ic_error_outline, statusIcon(StatusKind.Overdue))
        assertEquals(Res.drawable.ic_check, statusIcon(StatusKind.Done))
    }

    @Test
    fun theIconIsDecorativeAndTheStateIsReadAsWords() = runComposeUiTest {
        showLabel(StatusKind.Overdue)

        onNodeWithText("Vencida").assertExists()
        val described = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription), useUnmergedTree = true)
        assertEquals(0, described.fetchSemanticsNodes().size, "the icon must be hidden from screen readers")
    }

    private fun heightAtScale(fontScale: Float): Dp {
        var height = 0.dp
        runComposeUiTest {
            showLabel(StatusKind.Postponed, text = "Pospuesta hasta el lunes", width = 130.dp, fontScale = fontScale)
            height = boundsOf("label").let { (it.bottom - it.top).dp }
            assertNoTextOverflow()
        }
        return height
    }

    @Test
    fun growsWithLargeTextWithoutCuttingAnything() {
        val normal = heightAtScale(1f)

        listOf(2f, 3f).forEach { scale ->
            assertTrue(heightAtScale(scale) > normal, "the label must grow with a text scale of $scale")
        }
    }
}
