package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.font.FontFamily
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.FontResource
import org.jetbrains.compose.resources.InternalResourceApi
import org.jetbrains.compose.resources.ResourceItem

@OptIn(ExperimentalTestApi::class, InternalResourceApi::class, ExperimentalResourceApi::class)
class FontFamilyTest : ComposeTestBase() {

    @Test
    fun loadsTheBundledAtkinsonHyperlegibleFonts() = runComposeUiTest {
        var family: FontFamily = FontFamily.Default

        setContent { family = rememberAtkinsonHyperlegible() }
        waitUntil(timeoutMillis = 10_000) { family != FontFamily.Default }

        assertNotEquals(FontFamily.Default, family)
    }

    @Test
    fun fallsBackToTheSystemFontWhenAFontCannotBeLoaded() = runComposeUiTest {
        val missing = FontResource(
            "font:missing",
            setOf(ResourceItem(emptySet(), "font/this_font_does_not_exist.ttf", -1, -1)),
        )
        var family: FontFamily? = null

        setContent { family = rememberFontFamily(regular = missing, bold = missing) }
        waitForIdle()

        assertEquals(FontFamily.Default, family)
    }
}
