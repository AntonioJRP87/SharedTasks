package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContrastPairsTest {

    private fun assertNoFailures(cases: List<ContrastCase>) {
        val failures = contrastFailures(cases)
        assertTrue(failures.isEmpty(), "Pairs below the minimum contrast: " + failures.joinToString("; "))
    }

    @Test
    fun lightPairsMeetTheMinimumContrast() {
        assertNoFailures(lightContrastCases(resolveColors(darkTheme = false, highContrast = false)))
    }

    @Test
    fun darkPairsMeetTheMinimumContrast() {
        assertNoFailures(darkContrastCases(resolveColors(darkTheme = true, highContrast = false)))
    }

    @Test
    fun lightPairsMeetTheMinimumContrastInHighContrast() {
        assertNoFailures(lightContrastCases(resolveColors(darkTheme = false, highContrast = true)))
    }

    @Test
    fun darkPairsMeetTheMinimumContrastInHighContrast() {
        assertNoFailures(darkContrastCases(resolveColors(darkTheme = true, highContrast = true)))
    }

    @Test
    fun computedRatiosMatchTheOnesDocumentedInTheKit() {
        val cases = lightContrastCases(LightColors) + darkContrastCases(DarkColors)
        val mismatches = cases.filter {
            abs(contrastRatio(it.foreground, it.background) - it.documentedRatio) > 0.01
        }.map { it.name }
        assertTrue(mismatches.isEmpty(), "Ratios that differ from the kit: $mismatches")
    }

    @Test
    fun theKitTableIsFullyCovered() {
        assertEquals(33, lightContrastCases(LightColors).size)
        assertEquals(24, darkContrastCases(DarkColors).size)
    }

    @Test
    fun aPairBelowTheMinimumIsReportedWithItsNameAndRatio() {
        val foreground = Color(0xFF777777)
        val background = Color(0xFF888888)
        val case = ContrastCase("Invented low contrast pair", foreground, background, TEXT_MIN, 0.0)

        val failures = contrastFailures(listOf(case))

        assertEquals(1, failures.size)
        assertTrue(failures.single().contains("Invented low contrast pair"))
        assertTrue(failures.single().contains(formatRatio(contrastRatio(foreground, background))))
    }

    @Test
    fun aPairAtOrAboveTheMinimumIsNotReported() {
        val case = ContrastCase("Black on white", Color.Black, Color.White, TEXT_MIN, 21.0)
        assertTrue(contrastFailures(listOf(case)).isEmpty())
    }

    @Test
    fun theMinimumForUiElementsIsLowerThanForText() {
        // A ratio of about 3.4 passes as a UI element but fails as text.
        val foreground = Color(0xFF8E8A93)
        val background = Color(0xFFFFFFFF)
        assertTrue(contrastFailures(listOf(ContrastCase("UI", foreground, background, UI_MIN, 3.38))).isEmpty())
        assertEquals(1, contrastFailures(listOf(ContrastCase("Text", foreground, background, TEXT_MIN, 3.38))).size)
    }
}
