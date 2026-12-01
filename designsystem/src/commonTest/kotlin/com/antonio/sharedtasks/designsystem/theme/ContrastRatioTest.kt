package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

class ContrastRatioTest {

    @Test
    fun blackOnWhiteIs21() {
        assertEquals(21.0, contrastRatio(Color.Black, Color.White), 0.001)
    }

    @Test
    fun sameColorIs1() {
        assertEquals(1.0, contrastRatio(Color(0xFF1F4E9C), Color(0xFF1F4E9C)), 0.001)
    }

    @Test
    fun orderOfTheColorsDoesNotMatter() {
        val a = Color(0xFF1C1B1F)
        val b = Color(0xFFF7F5F1)
        assertEquals(contrastRatio(a, b), contrastRatio(b, a), 0.0)
    }

    @Test
    fun matchesTheLightValueDocumentedInTheKit() {
        // "Texto principal sobre fondo", modo claro: 15.73:1
        assertEquals(15.73, contrastRatio(Color(0xFF1C1B1F), Color(0xFFF7F5F1)), 0.01)
    }

    @Test
    fun matchesTheDarkValueDocumentedInTheKit() {
        // "Texto principal sobre fondo", modo oscuro: 15.66:1
        assertEquals(15.66, contrastRatio(Color(0xFFECEAF0), Color(0xFF121216)), 0.01)
    }
}
