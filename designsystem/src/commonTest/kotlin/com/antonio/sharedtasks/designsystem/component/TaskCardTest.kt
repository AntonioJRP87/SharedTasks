package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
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
import com.antonio.sharedtasks.designsystem.boundsOf
import com.antonio.sharedtasks.designsystem.capture
import com.antonio.sharedtasks.designsystem.setThemedContent
import com.antonio.sharedtasks.designsystem.theme.AppColors
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.DarkColors
import com.antonio.sharedtasks.designsystem.theme.LightColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TaskCardTest : ComposeTestBase() {

    private val modes = listOf(false to LightColors, true to DarkColors)

    private fun eachMode(block: ComposeUiTest.(dark: Boolean, colors: AppColors) -> Unit) =
        modes.forEach { (dark, colors) -> runComposeUiTest { block(dark, colors) } }

    private val title = "Pasar la ITV del coche"
    private val date = "19 nov · faltan 7 días"
    private val description = "$title. Responsable: Álex, tú. Vence el 19 de noviembre, en 7 días. Pendiente."

    private fun ComposeUiTest.showCard(
        title: String = this@TaskCardTest.title,
        status: StatusKind = StatusKind.Pending,
        dark: Boolean = false,
        fontScale: Float = 1f,
        keyboardInput: Boolean = false,
        onClick: () -> Unit = {},
    ) {
        setThemedContent(darkTheme = dark, fontScale = fontScale, keyboardInput = keyboardInput) {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                Box(Modifier.testTag("area").background(AppTheme.colors.background).padding(24.dp).width(300.dp)) {
                    TaskCard(
                        title = title,
                        dateText = date,
                        status = status,
                        statusText = "Pendiente",
                        description = description,
                        onClick = onClick,
                        modifier = Modifier.testTag("card"),
                        responsible = { Box(Modifier.testTag("responsible").size(20.dp)) },
                    )
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.textBounds(text: String) = onNode(hasText(text), useUnmergedTree = true).getBoundsInRoot()

    // --- Look ---

    @Test
    fun aCardHasASurfaceFillABorderAndTheTextColors() = eachMode { dark, colors ->
        showCard(dark = dark)
        val b = boundsOf("card")
        val area = capture("area")

        assertNear(colors.surface, area.colorAt(b.left + 6f, b.midY), "fill, dark=$dark")
        assertNear(colors.border, area.colorAt(b.left + 0.5f, b.midY), "border, dark=$dark")
        val t = textBounds(title)
        assertTrue(area.countNear(colors.text, t.left.value, t.right.value, t.top.value, t.bottom.value) >= 8, "title color, dark=$dark")
        val d = textBounds(date)
        assertTrue(area.countNear(colors.textSecondary, d.left.value, d.right.value, d.top.value, d.bottom.value) >= 8, "date color, dark=$dark")
        // The soft edges of the main text color are also gray, so the main color itself must be absent
        assertEquals(
            0,
            area.countNear(colors.text, d.left.value, d.right.value, d.top.value, d.bottom.value),
            "the date must not use the main text color, dark=$dark",
        )
    }

    @Test
    fun aPressedCardUsesTheBorderColorAsFill() = eachMode { dark, colors ->
        showCard(dark = dark)
        val b = boundsOf("card")

        onNodeWithTag("card").performTouchInput { down(center) }
        // Inside a scrollable container the pressed state waits 100 ms, to tell a tap from a scroll
        mainClock.advanceTimeBy(200)
        waitForIdle()

        assertNear(colors.border, capture("area").colorAt(b.left + 6f, b.midY), "pressed fill, dark=$dark")
        onNodeWithTag("card").performTouchInput { up() }
    }

    @Test
    fun showsAFocusRingWhenFocused() = runComposeUiTest {
        showCard(keyboardInput = true)
        val b = boundsOf("card")
        assertNear(LightColors.background, capture("area").colorAt(b.left - 3.5f, b.midY), "no ring before focus")

        onNodeWithTag("card").requestFocus()
        waitForIdle()

        assertNear(LightColors.primary, capture("area").colorAt(b.left - 3.5f, b.midY), "focus ring")
    }

    // --- Content ---

    @Test
    fun showsTheTitleTheDateTheStatusLabelAndTheResponsiblePerson() = runComposeUiTest {
        showCard(status = StatusKind.Overdue)

        onNode(hasText(title), useUnmergedTree = true).assertExists()
        onNode(hasText(date), useUnmergedTree = true).assertExists()
        onNode(hasText("Pendiente"), useUnmergedTree = true).assertExists()
        onNodeWithTag("responsible", useUnmergedTree = true).assertExists()
    }

    @Test
    fun theStatusLabelOfTheCardUsesTheColorsOfItsState() = runComposeUiTest {
        showCard(status = StatusKind.Overdue)
        val label = textBounds("Pendiente")

        val pixels = capture("area").countNear(LightColors.overdue.text, label.left.value, label.right.value, label.top.value, label.bottom.value)

        assertTrue(pixels >= 8, "the label of an overdue task must use the overdue colors")
    }

    // --- Semantics ---

    @Test
    fun isReadAsASingleButtonWithTheDescriptionItReceives() = runComposeUiTest {
        showCard()

        onNode(hasContentDescription(description))
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        assertEquals(1, onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().size)
    }

    @Test
    fun clicksReachTheCaller() = runComposeUiTest {
        var clicks = 0
        showCard { clicks++ }

        onNodeWithTag("card").performClick()

        assertEquals(1, clicks)
    }

    // --- Large text ---

    private val longTitle = "Renovar el seguro del hogar antes de que venza la póliza actual y avisar a la aseguradora"

    private fun heightAtScale(fontScale: Float): Dp {
        var height = 0.dp
        runComposeUiTest {
            showCard(title = longTitle, fontScale = fontScale)
            height = onNodeWithTag("card").getBoundsInRoot().height
            assertNoTextOverflow()
        }
        return height
    }

    @Test
    fun theTitleIsNeverCutAndTheCardGrowsWithLargeText() {
        val normal = heightAtScale(1f)

        listOf(2f, 3f).forEach { scale ->
            assertTrue(heightAtScale(scale) > normal, "the card must grow with a text scale of $scale")
        }
    }
}
