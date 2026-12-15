package com.antonio.sharedtasks.designsystem.gallery

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import com.antonio.sharedtasks.designsystem.assertNoTextOverflow
import com.antonio.sharedtasks.designsystem.setThemedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The gallery that shows every component in every state: one title, plus one section per component. */
@OptIn(ExperimentalTestApi::class)
class ComponentGalleryTest : ComposeTestBase() {

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun ComposeUiTest.assertShown(text: String) {
        assertTrue(
            onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "'$text' is not in the gallery",
        )
    }

    @Test
    fun hasATitleAndOneHeadingForEachOfTheNineComponents() = runComposeUiTest {
        setThemedContent { ComponentGallery() }
        waitForIdle()
        assertEquals(10, onAllNodes(isHeading, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun theStatusSectionShowsTheFourStatesOfATask() = runComposeUiTest {
        // The section alone: the task cards of the gallery also show some of the labels
        setThemedContent { StatusLabelsSection() }
        waitForIdle()
        listOf("Pendiente", "Pospuesta", "Vencida", "Hecha").forEach { assertShown(it) }
    }

    @Test
    fun showsAPersonWithoutNameAsQuestionMark() = runComposeUiTest {
        setThemedContent { ComponentGallery() }
        waitForIdle()
        assertShown("?")
        assertTrue(
            onAllNodes(hasContentDescription("Persona sin nombre"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun theBottomSheetIsClosedUntilAskedFor() = runComposeUiTest {
        setThemedContent { ComponentGallery() }
        waitForIdle()
        assertTrue(onAllNodes(hasContentDescription("Cerrar"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun theBottomSheetCanStartOpen() = runComposeUiTest {
        setThemedContent(reducedMotion = true) { ComponentGallery(sheetInitiallyOpen = true) }
        waitForIdle()
        assertTrue(onAllNodes(hasContentDescription("Cerrar"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun noTextIsCutOffAtNormalSize() = runComposeUiTest {
        setThemedContent { ComponentGallery() }
        waitForIdle()
        assertNoTextOverflow()
    }

    @Test
    fun noTextIsCutOffAtDoubleSize() = runComposeUiTest {
        setThemedContent(fontScale = 2f) { ComponentGallery() }
        waitForIdle()
        assertNoTextOverflow()
    }
}
