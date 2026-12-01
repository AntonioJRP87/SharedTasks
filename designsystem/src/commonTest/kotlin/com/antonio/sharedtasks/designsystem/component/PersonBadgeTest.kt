package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import com.antonio.sharedtasks.designsystem.theme.PersonColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PersonInitialTest {

    @Test
    fun theInitialIsTheFirstLetterInUpperCase() {
        assertEquals("Á", initialOf("Álex"))
        assertEquals("M", initialOf("marta"))
        assertEquals("Ñ", initialOf("ñandú"))
    }

    @Test
    fun spacesAroundTheNameAreIgnored() {
        assertEquals("M", initialOf("  Marta "))
    }

    @Test
    fun aNameWithoutLettersGetsANeutralSymbol() {
        assertEquals("?", initialOf(""))
        assertEquals("?", initialOf("   "))
    }

    @Test
    fun aCharacterMadeOfTwoCodeUnitsIsNotSplit() {
        assertEquals("😀", initialOf("😀 Bob"))
    }
}

@OptIn(ExperimentalTestApi::class)
class PersonBadgeTest : ComposeTestBase() {

    private val modes = listOf(false to LightColors, true to DarkColors)

    private val initialStyles = listOf(PersonStyle.Purple, PersonStyle.Tile, PersonStyle.Teal, PersonStyle.Graphite)

    private fun PersonStyle.colorsIn(colors: AppColors): PersonColors = when (this) {
        PersonStyle.Purple -> colors.personPurple
        PersonStyle.Tile -> colors.personTile
        PersonStyle.Teal -> colors.personTeal
        PersonStyle.Graphite -> colors.personGraphite
        PersonStyle.Both -> colors.personBoth
    }

    /** One composition per case: a test can compose only once. */
    private fun eachStyleAndMode(styles: List<PersonStyle>, block: ComposeUiTest.(style: PersonStyle, dark: Boolean, colors: AppColors) -> Unit) =
        styles.forEach { style -> modes.forEach { (dark, colors) -> runComposeUiTest { block(style, dark, colors) } } }

    private fun ComposeUiTest.showBadge(
        name: String = "Marta",
        style: PersonStyle = PersonStyle.Tile,
        dark: Boolean = false,
        size: Dp = 32.dp,
        announceName: Boolean = false,
        fontScale: Float = 1f,
    ) {
        setThemedContent(darkTheme = dark, fontScale = fontScale) {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                Box(Modifier.testTag("area").background(AppTheme.colors.background).padding(24.dp)) {
                    PersonBadge(name, style, Modifier.testTag("badge"), size = size, announceName = announceName)
                }
            }
        }
        waitForIdle()
    }

    // --- Look ---

    @Test
    fun eachColorStyleShowsTheInitialOnItsOwnColors() = eachStyleAndMode(initialStyles) { style, dark, colors ->
        showBadge(style = style, dark = dark)
        val b = boundsOf("badge")
        val area = capture("area")
        val tokens = style.colorsIn(colors)

        assertNear(tokens.container, area.colorAt(b.left + 3f, b.midY), "fill of $style, dark=$dark")
        val initial = area.countNear(tokens.content, b.left + 6f, b.right - 6f, b.top + 6f, b.bottom - 6f)
        assertTrue(initial >= 8, "the initial must use the content color of $style, dark=$dark")
    }

    @Test
    fun theInitialIsShownInUpperCase() = runComposeUiTest {
        // A decorative badge hides its text from the semantics, so ask it to announce its name
        showBadge(name = "marta", announceName = true)

        onNode(hasText("M"), useUnmergedTree = true).assertExists()
    }

    @Test
    fun theBadgeIsACircle() = eachStyleAndMode(initialStyles.take(1)) { style, dark, colors ->
        showBadge(style = style, dark = dark)
        val b = boundsOf("badge")
        val area = capture("area")

        assertNear(colors.background, area.colorAt(b.left + 1f, b.top + 1f), "corner of the badge, dark=$dark")
        assertNear(style.colorsIn(colors).container, area.colorAt(b.left + 3f, b.midY), "side of the badge, dark=$dark")
    }

    @Test
    fun theBothVariantShowsAnIconInsteadOfAnInitial() = eachStyleAndMode(listOf(PersonStyle.Both)) { style, dark, colors ->
        // announceName keeps the texts in the semantics tree, so that "no initial" is a real check
        showBadge(name = "Ambos", style = style, dark = dark, announceName = true)
        val b = boundsOf("badge")
        val tokens = style.colorsIn(colors)

        assertNear(tokens.container, capture("area").colorAt(b.left + 3f, b.midY), "fill of the Both badge, dark=$dark")
        val icon = capture("area").countNotNear(tokens.container, b.left + 7f, b.right - 7f, b.top + 7f, b.bottom - 7f)
        assertTrue(icon >= 8, "the Both badge must show an icon, dark=$dark")
        onNode(hasText("A"), useUnmergedTree = true).assertDoesNotExist()
    }

    // --- A person without a name ---

    @Test
    fun aPersonWithoutANameShowsANeutralSymbol() = runComposeUiTest {
        showBadge(name = "")

        onNode(hasText("?"), useUnmergedTree = true).assertExists()
    }

    @Test
    fun aPersonWithoutANameIsReadAsSuch() = runComposeUiTest {
        showBadge(name = "   ")

        onNodeWithTag("badge")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Persona sin nombre")))
    }

    // --- Accessibility of a named person ---

    @Test
    fun aNamedBadgeIsDecorativeBecauseTheNameIsReadFromTheTextNextToIt() = runComposeUiTest {
        setThemedContent {
            Row(Modifier.testTag("row").semantics(mergeDescendants = true) {}) {
                PersonBadge("Marta", PersonStyle.Tile)
                BasicText("Marta")
            }
        }
        waitForIdle()

        // Only the name is read, not the initial "M" as well
        onNodeWithTag("row").assert(SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString("Marta"))))
    }

    @Test
    fun aNamedBadgeCanAnnounceItsNameWhenThereIsNoTextNextToIt() = runComposeUiTest {
        showBadge(name = "Marta", announceName = true)

        onNodeWithTag("badge").assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Marta")))
    }

    // --- Size ---

    @Test
    fun hasTheRequestedSize() = runComposeUiTest {
        showBadge(size = 48.dp)

        val b = boundsOf("badge")
        assertEquals(48f, b.right - b.left, 1f)
        assertEquals(48f, b.bottom - b.top, 1f)
    }

    private fun sideAtScale(fontScale: Float): Pair<Float, Float> {
        var width = 0f
        var height = 0f
        runComposeUiTest {
            // announceName keeps the initial in the semantics tree, which the overflow check needs
            showBadge(fontScale = fontScale, announceName = true)
            val b = onNodeWithTag("badge").getBoundsInRoot()
            width = b.right.value - b.left.value
            height = b.bottom.value - b.top.value
            assertNoTextOverflow()
        }
        return width to height
    }

    @Test
    fun staysACircleAndGrowsToFitTheInitialWithLargeText() {
        val (normalWidth, _) = sideAtScale(1f)

        listOf(2f, 3f).forEach { scale ->
            val (width, height) = sideAtScale(scale)
            assertEquals(width, height, 1f, "the badge must stay square at a text scale of $scale")
            assertTrue(width >= normalWidth, "the badge must not shrink at a text scale of $scale")
        }
        assertTrue(sideAtScale(3f).first > normalWidth, "the badge must grow to fit the initial at a text scale of 3")
    }
}
