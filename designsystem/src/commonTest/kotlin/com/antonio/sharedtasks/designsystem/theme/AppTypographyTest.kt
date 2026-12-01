package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppTypographyTest {

    private val family = FontFamily.Serif
    private val typography = appTypography(family)

    private val styles = mapOf(
        "screenTitle" to typography.screenTitle,
        "sheetTitle" to typography.sheetTitle,
        "sectionTitle" to typography.sectionTitle,
        "cardTitle" to typography.cardTitle,
        "body" to typography.body,
        "secondary" to typography.secondary,
        "label" to typography.label,
    )

    @Test
    fun everySizeAndLineHeightIsInScalablePixels() {
        styles.forEach { (name, style) ->
            assertTrue(style.fontSize.isSp, "$name font size must be in sp")
            assertTrue(style.lineHeight.isSp, "$name line height must be in sp")
        }
    }

    @Test
    fun noTextIsSmallerThan14sp() {
        styles.forEach { (name, style) ->
            assertTrue(style.fontSize.value >= 14f, "$name is smaller than 14sp")
        }
    }

    @Test
    fun matchesTheScaleOfTheKit() {
        // design/tokens/typography.json: size, line height and weight of each style
        val expected = mapOf(
            "screenTitle" to Triple(28f to 35f, FontWeight.Bold, 0),
            "sheetTitle" to Triple(22f to 29f, FontWeight.Bold, 0),
            "sectionTitle" to Triple(20f to 26f, FontWeight.Bold, 0),
            "cardTitle" to Triple(17f to 23f, FontWeight.Bold, 0),
            "body" to Triple(16f to 24f, FontWeight.Normal, 0),
            "secondary" to Triple(15f to 21f, FontWeight.Normal, 0),
            "label" to Triple(14f to 20f, FontWeight.Bold, 0),
        )
        assertEquals(expected.keys, styles.keys)
        expected.forEach { (name, spec) ->
            val style = styles.getValue(name)
            assertEquals(spec.first.first, style.fontSize.value, "$name size")
            assertEquals(spec.first.second, style.lineHeight.value, "$name line height")
            assertEquals(spec.second, style.fontWeight, "$name weight")
        }
    }

    @Test
    fun usesTheGivenFontFamilyInEveryStyle() {
        styles.forEach { (name, style) -> assertEquals(family, style.fontFamily, "$name font family") }
    }
}
