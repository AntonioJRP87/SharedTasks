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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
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
import com.antonio.sharedtasks.designsystem.theme.Sizes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FilterChipTest : ComposeTestBase() {

    private val modes = listOf(false to LightColors, true to DarkColors)

    private fun eachMode(block: ComposeUiTest.(dark: Boolean, colors: AppColors) -> Unit) =
        modes.forEach { (dark, colors) -> runComposeUiTest { block(dark, colors) } }

    private fun ComposeUiTest.showChip(selected: Boolean, dark: Boolean = false, keyboardInput: Boolean = false, onClick: () -> Unit = {}) {
        setThemedContent(darkTheme = dark, keyboardInput = keyboardInput) {
            Box(Modifier.testTag("area").background(AppTheme.colors.background).padding(24.dp)) {
                FilterChip(text = "Mías", selected = selected, onClick = onClick, modifier = Modifier.testTag("chip"))
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.fillColor() = boundsOf("chip").let { capture("area").colorAt(it.left + 10f, it.midY) }

    /** The text starts 16 dp in, or 36 dp in when a 16 dp check mark and a 4 dp gap come before it. */
    private fun ComposeUiTest.textPixels(color: androidx.compose.ui.graphics.Color, afterMark: Boolean): Int {
        val b = boundsOf("chip")
        val from = if (afterMark) b.left + 36f else b.left + 16f
        return capture("area").countNear(color, from, b.right - 12f, b.midY - 8f, b.midY + 8f)
    }

    // --- Look ---

    @Test
    fun anUnselectedChipHasASurfaceFillABorderAndTheTextColor() = eachMode { dark, colors ->
        showChip(selected = false, dark = dark)
        val b = boundsOf("chip")

        assertNear(colors.surface, fillColor(), "unselected fill, dark=$dark")
        // The chip is 37 dp tall inside 48 dp, so its border falls between two pixels and is blended
        assertNear(colors.controlBorder, capture("area").colorAt(b.left + 0.5f, b.midY), "unselected border, dark=$dark", tolerance = 0.08f)
        assertTrue(textPixels(colors.text, afterMark = false) >= 8, "unselected text color, dark=$dark")
    }

    @Test
    fun aSelectedChipHasThePrimaryFillAndAMark() = eachMode { dark, colors ->
        showChip(selected = true, dark = dark)
        val b = boundsOf("chip")

        assertNear(colors.primary, fillColor(), "selected fill, dark=$dark")
        assertTrue(textPixels(colors.onPrimary, afterMark = true) >= 8, "selected text color, dark=$dark")
        val mark = capture("area").countNear(colors.onPrimary, b.left + 18f, b.left + 30f, b.midY - 8f, b.midY + 8f)
        assertTrue(mark >= 5, "the selected chip must show a check mark, dark=$dark")
    }

    /** How far from the left of the chip its text starts, in dp. */
    private fun ComposeUiTest.textStart(): Float {
        val chipLeft = boundsOf("chip").left
        val textLeft = onNode(androidx.compose.ui.test.hasText("Mías"), useUnmergedTree = true).getBoundsInRoot().left.value
        return textLeft - chipLeft
    }

    @Test
    fun anUnselectedChipStartsItsTextAtThePadding() = runComposeUiTest {
        showChip(selected = false)

        assertEquals(16f, textStart(), 1f)
    }

    @Test
    fun aSelectedChipMakesRoomForTheMarkBeforeItsText() = runComposeUiTest {
        showChip(selected = true)

        // 16 dp of padding + 16 dp of check mark + 4 dp between the mark and the text
        assertEquals(36f, textStart(), 1f)
    }

    @Test
    fun aPressedChipUsesTheBorderColor() = eachMode { dark, colors ->
        showChip(selected = false, dark = dark)

        onNodeWithTag("chip").performTouchInput { down(center) }
        waitForIdle()

        assertNear(colors.border, fillColor(), "pressed fill, dark=$dark")
        onNodeWithTag("chip").performTouchInput { up() }
    }

    @Test
    fun showsAFocusRingAroundTheChipWhenFocused() = runComposeUiTest {
        showChip(selected = false, keyboardInput = true)
        val b = boundsOf("chip")
        assertNear(LightColors.background, capture("area").colorAt(b.left - 3.5f, b.midY), "no ring before focus")

        onNodeWithTag("chip").requestFocus()
        waitForIdle()

        assertNear(LightColors.primary, capture("area").colorAt(b.left - 3.5f, b.midY), "focus ring")
    }

    // --- Semantics and touch ---

    @Test
    fun isAnOptionThatReportsWhetherItIsSelected() = runComposeUiTest {
        showChip(selected = true)
        onNodeWithTag("chip")
            .assertTextEquals("Mías")
            .assertIsSelected()
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
    }

    @Test
    fun anUnselectedChipReportsThatItIsNotSelected() = runComposeUiTest {
        showChip(selected = false)

        onNodeWithTag("chip").assertIsNotSelected()
    }

    @Test
    fun clicksReachTheCaller() = runComposeUiTest {
        var clicks = 0
        showChip(selected = false) { clicks++ }

        onNodeWithTag("chip").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun hasAtLeastTheMinimumTouchTargetEvenThoughItLooksSmaller() = runComposeUiTest {
        showChip(selected = false)

        onNodeWithTag("chip").assertWidthIsAtLeast(Sizes.minTouchTarget).assertHeightIsAtLeast(Sizes.minTouchTarget)
    }

    // --- Group ---

    private val options = listOf("Todas", "Mías", "De mi pareja", "De ambos")

    private fun ComposeUiTest.showGroup(fontScale: Float = 1f, onSelected: (String) -> Unit = {}) {
        setThemedContent(fontScale = fontScale) {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                Box(Modifier.width(260.dp).padding(8.dp)) {
                    var selected by remember { mutableStateOf("Todas") }
                    FilterChipGroup(
                        options = options,
                        selected = selected,
                        onSelected = {
                            selected = it
                            onSelected(it)
                        },
                        optionText = { it },
                        groupLabel = "Filtrar por responsable",
                        modifier = Modifier.testTag("group"),
                    )
                }
            }
        }
        waitForIdle()
    }

    @Test
    fun theGroupDescribesItselfAsACollectionWithALabel() = runComposeUiTest {
        showGroup()

        onNodeWithTag("group")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.CollectionInfo, CollectionInfo(rowCount = 1, columnCount = 4)))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Filtrar por responsable")))
    }

    @Test
    fun eachChipOfTheGroupKnowsItsPosition() = runComposeUiTest {
        showGroup()

        options.forEachIndexed { index, option ->
            val atPosition = SemanticsMatcher("is item $index of ${options.size}") { node ->
                node.config.getOrNull(SemanticsProperties.CollectionItemInfo)?.let { info ->
                    info.rowIndex == 0 && info.columnIndex == index && info.columnSpan == 1
                } == true
            }
            onNode(androidx.compose.ui.test.hasText(option)).assert(atPosition)
        }
    }

    @Test
    fun selectingAChipOfTheGroupMovesTheSelectionAndTellsTheCaller() = runComposeUiTest {
        var chosen: String? = null
        showGroup { chosen = it }
        onNode(androidx.compose.ui.test.hasText("Todas")).assertIsSelected()

        onNode(androidx.compose.ui.test.hasText("De mi pareja")).performClick()

        assertEquals("De mi pareja", chosen)
        onNode(androidx.compose.ui.test.hasText("De mi pareja")).assertIsSelected()
        onNode(androidx.compose.ui.test.hasText("Todas")).assertIsNotSelected()
    }

    private fun groupHeightAtScale(fontScale: Float): androidx.compose.ui.unit.Dp {
        var height = 0.dp
        runComposeUiTest {
            showGroup(fontScale = fontScale)
            height = onNodeWithTag("group").getBoundsInRoot().height
            assertNoTextOverflow()
        }
        return height
    }

    @Test
    fun theGroupWrapsToMoreRowsWithLargeText() {
        val normal = groupHeightAtScale(1f)

        listOf(2f, 3f).forEach { scale ->
            assertTrue(groupHeightAtScale(scale) > normal, "the group must grow with a text scale of $scale")
        }
    }
}
