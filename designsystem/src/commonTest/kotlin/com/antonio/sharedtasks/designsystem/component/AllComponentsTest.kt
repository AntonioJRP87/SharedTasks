package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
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
import com.antonio.sharedtasks.designsystem.theme.resolveColors
import kotlin.test.Test
import kotlin.test.assertTrue

/** The nine components of the design system, one by one and all together, in every mode and text size. */
@OptIn(ExperimentalTestApi::class)
class AllComponentsTest : ComposeTestBase() {

    private val date = "19 nov · faltan 7 días"

    // --- All together, with large text ---

    @Composable
    private fun EveryComponent() {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AppButton("Guardar la tarea", {}, Modifier.testTag("first"), ButtonStyle.Primary)
            AppButton("Posponer", {}, style = ButtonStyle.Secondary)
            AppTextField("Fecha límite", "12/11/2025", {}, helper = "Formato: día/mes/año", error = "Esa fecha ya ha pasado. Elige hoy o un día posterior.")
            FilterChipGroup(listOf("Todas", "Mías", "De mi pareja", "De ambos"), "Todas", {}, { it }, "Filtrar por responsable")
            StatusLabel(StatusKind.Postponed, "Pospuesta")
            TaskCard("Pasar la ITV del coche", date, StatusKind.Overdue, "Vencida", "Pasar la ITV del coche. Vencida.", {}) {
                PersonBadge("Marta", PersonStyle.Teal, announceName = true)
            }
            PersonBadge("Ambos", PersonStyle.Both, announceName = true)
            AppSwitch(checked = true, onCheckedChange = {})
            UndoSnackbar("Reasignada a Marta.", {}, Modifier.testTag("last"))
        }
    }

    private fun ComposeUiTest.showEverything(fontScale: Float, withSheet: Boolean = false) {
        setThemedContent(fontScale = fontScale) {
            Box(Modifier.testTag("scroll").verticalScroll(rememberScrollState())) {
                Box(Modifier.padding(24.dp).width(312.dp)) { EveryComponent() }
            }
            if (withSheet) {
                BottomSheet(onDismiss = {}, title = "Posponer o reasignar", subtitle = "Pasar la ITV del coche · vence el 19 nov") {
                    BasicText("Posponer 1 día")
                    BasicText("Reasignar a mi pareja")
                }
            }
        }
        waitForIdle()
    }

    private fun heightAtScale(fontScale: Float): Dp {
        var height = 0.dp
        runComposeUiTest {
            showEverything(fontScale, withSheet = true)
            // Unclipped: with large text the last component is off the screen and would be cut at its edge
            height = onNodeWithTag("first").getUnclippedBoundsInRoot().let { first ->
                // The last component sits at the bottom, so its bottom edge is the height of everything
                onNodeWithTag("last", useUnmergedTree = true).getUnclippedBoundsInRoot().bottom - first.top
            }
            assertNoTextOverflow()
        }
        return height
    }

    @Test
    fun noTextIsCutInAnyComponentWithLargeText() {
        val normal = heightAtScale(1f)

        listOf(2f, 3f, 4f).forEach { scale ->
            assertTrue(heightAtScale(scale) > normal, "the components must grow with a text scale of $scale")
        }
    }

    @Test
    fun whenTheComponentsAreTallerThanTheScreenYouCanScrollToTheLastOne() = runComposeUiTest {
        showEverything(fontScale = 4f)

        val scrollRange = onNodeWithTag("scroll").fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue(scrollRange.maxValue() > 0f, "with text four times bigger the content must need scrolling")

        onNodeWithTag("scroll").performScrollToNode(hasTestTag("last"))
        onNodeWithTag("last").assertIsDisplayed()
    }

    // --- Every component, in every mode ---

    private class Part(val name: String, val content: @Composable () -> Unit, val check: ComposeUiTest.(AppColors) -> Unit)

    private fun ComposeUiTest.fillAt(colors: AppColors, tag: String, expected: androidx.compose.ui.graphics.Color, what: String, xOffset: Float = 8f) {
        val b = boundsOf(tag)
        assertNear(expected, capture("area").colorAt(b.left + xOffset, b.midY), what)
    }

    private val parts = listOf(
        Part("primary button", { AppButton("Guardar", {}, Modifier.testTag("part")) }) { c ->
            fillAt(c, "part", c.primary, "primary button fill", xOffset = 12f)
        },
        Part("secondary button", { AppButton("Posponer", {}, Modifier.testTag("part"), ButtonStyle.Secondary) }) { c ->
            val b = boundsOf("part")
            val edge = capture("area").rowColors(b.top + 0.5f, b.left + 30f, b.right - 30f)
            assertTrue(edge.all { it.isNear(c.controlBorder) }, "secondary button border")
        },
        Part("text field", { AppTextField("Fecha límite", "12/11/2025", {}) }) { c ->
            val box = onNode(hasContentDescription("Fecha límite")).getBoundsInRoot()
            val edge = capture("area").rowColors(box.top.value + 0.5f, box.left.value + 20f, box.right.value - 20f)
            assertTrue(edge.all { it.isNear(c.controlBorder) }, "text field border")
            assertNear(c.surface, capture("area").colorAt(box.left.value + 6f, (box.top.value + box.bottom.value) / 2f), "text field fill")
        },
        Part("filter chip", { FilterChip("Mías", selected = false, onClick = {}, modifier = Modifier.testTag("part")) }) { c ->
            val b = boundsOf("part")
            assertNear(c.surface, capture("area").colorAt(b.left + 10f, b.midY), "chip fill")
            // The border meets the curved end of the chip, where a pixel is only partly covered, so measure how much of
            // the way from the background to the border color the pixel has gone
            val pixel = capture("area").colorAt(b.left + 0.5f, b.midY)
            val coverage = (
                (c.background.red - pixel.red) / (c.background.red - c.controlBorder.red) +
                    (c.background.green - pixel.green) / (c.background.green - c.controlBorder.green) +
                    (c.background.blue - pixel.blue) / (c.background.blue - c.controlBorder.blue)
                ) / 3f
            assertTrue(coverage > 0.7f, "chip border color: it only goes $coverage of the way to ${c.controlBorder}")
        },
        Part("status label", { StatusLabel(StatusKind.Pending, "Pendiente", Modifier.testTag("part")) }) { c ->
            fillAt(c, "part", c.pending.container, "status label fill", xOffset = 6f)
        },
        Part("task card", { TaskCard("Pasar la ITV del coche", date, StatusKind.Pending, "Pendiente", "Descripción", {}, Modifier.testTag("part")) }) { c ->
            fillAt(c, "part", c.surface, "task card fill", xOffset = 6f)
            val d = onNode(hasText(date), useUnmergedTree = true).getBoundsInRoot()
            val pixels = capture("area").countNear(c.textSecondary, d.left.value, d.right.value, d.top.value, d.bottom.value)
            assertTrue(pixels >= 8, "task card date color")
        },
        Part("person badge", { PersonBadge("Marta", PersonStyle.Tile, Modifier.testTag("part")) }) { c ->
            fillAt(c, "part", c.personTile.container, "person badge fill", xOffset = 3f)
        },
        Part("switch", { AppSwitch(checked = true, onCheckedChange = {}, modifier = Modifier.testTag("part")) }) { c ->
            fillAt(c, "part", c.primary, "switch track", xOffset = 5f)
        },
        Part("undo message", { UndoSnackbar("Pospuesta al 22 nov.", {}, Modifier.testTag("part")) }) { c ->
            fillAt(c, "part", c.snackbar.container, "undo message bar")
        },
    )

    @Test
    fun everyComponentUsesTheTokensOfEachMode() {
        listOf(false to false, true to false, false to true, true to true).forEach { (dark, highContrast) ->
            val colors = resolveColors(darkTheme = dark, highContrast = highContrast)
            parts.forEach { part ->
                runComposeUiTest {
                    setThemedContent(darkTheme = dark, highContrast = highContrast) {
                        Box(Modifier.testTag("area").background(AppTheme.colors.background).padding(24.dp).width(340.dp)) { part.content() }
                    }
                    waitForIdle()
                    try {
                        part.check(this, colors)
                    } catch (e: AssertionError) {
                        throw AssertionError("${part.name}, dark=$dark, highContrast=$highContrast: ${e.message}", e)
                    }
                }
            }
        }
    }

    @Test
    fun theSheetUsesItsTokenInEveryMode() {
        listOf(false to false, true to false, false to true, true to true).forEach { (dark, highContrast) ->
            val colors = resolveColors(darkTheme = dark, highContrast = highContrast)
            runComposeUiTest {
                setThemedContent(darkTheme = dark, highContrast = highContrast) {
                    BottomSheet(onDismiss = {}, title = "Posponer o reasignar", modifier = Modifier.testTag("sheet")) {
                        BasicText("Contenido")
                    }
                }
                waitForIdle()

                val height = onNodeWithTag("sheet").getBoundsInRoot().height.value
                assertNear(colors.sheet, capture("sheet").colorAt(6f, height / 2f), "sheet, dark=$dark, highContrast=$highContrast")
            }
        }
    }
}
