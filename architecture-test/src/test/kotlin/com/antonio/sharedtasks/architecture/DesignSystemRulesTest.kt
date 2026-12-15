package com.antonio.sharedtasks.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.ext.list.withPackage
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Rules of specs 003 and 004: what the design system exposes and what its components and its gallery
 * are not allowed to contain.
 */
class DesignSystemRulesTest {

    private val componentPackage = "com.antonio.sharedtasks.designsystem.component"

    private val galleryPackage = "com.antonio.sharedtasks.designsystem.gallery"

    private val componentFiles
        get() = Konsist.scopeFromProduction().files.withPackage("$componentPackage..")

    private val galleryFiles
        get() = Konsist.scopeFromProduction().files.withPackage("$galleryPackage..")

    /**
     * The nine components of the design system. Two of them come with a part that goes with them:
     * the group of filter chips and the host that shows the message with "Deshacer".
     */
    private val expectedComposables = setOf(
        "AppButton",
        "AppTextField",
        "FilterChip",
        "FilterChipGroup",
        "StatusLabel",
        "TaskCard",
        "PersonBadge",
        "AppSwitch",
        "BottomSheet",
        "UndoSnackbar",
        "UndoSnackbarHost",
    )

    @Test
    fun theDesignSystemExposesExactlyTheNineComponents() {
        val exposed = Konsist.scopeFromProduction().functions()
            .filter { it.resideInPackage("$componentPackage..") }
            .filter { it.isTopLevel && it.hasAnnotationWithName("Composable") && it.hasPublicOrDefaultModifier }
            .map { it.name }
            .toSet()

        assertEquals(expectedComposables, exposed)
    }

    @Test
    fun componentsDoNotUseColorLiterals() {
        val colorLiteral = Regex("""Color\(\s*(0x|\d)""")

        componentFiles.assertFalse { colorLiteral.containsMatchIn(withoutComments(it.text)) }
    }

    @Test
    fun componentsDoNotContainTextsOfTheirOwn() {
        // The only literal allowed is the neutral symbol shown for a person without a name (FR-28)
        componentFiles.assertTrue { file ->
            stringLiterals(withoutComments(file.text)).all { it.isBlank() || it == "?" }
        }
    }

    @Test
    fun theGalleryIsNotCountedAsAComponent() {
        val galleryComposables = Konsist.scopeFromProduction().functions()
            .filter { it.resideInPackage("$galleryPackage..") }
            .filter { it.isTopLevel && it.hasAnnotationWithName("Composable") && it.hasPublicOrDefaultModifier }
            .map { it.name }
            .toSet()

        assertEquals(setOf("ComponentGallery"), galleryComposables)
        assertFalse("ComponentGallery" in expectedComposables)
    }

    @Test
    fun theGalleryDoesNotUseColorLiterals() {
        val colorLiteral = Regex("""Color\(\s*(0x|\d)""")

        galleryFiles.assertFalse { colorLiteral.containsMatchIn(withoutComments(it.text)) }
    }

    @Test
    fun theGalleryDoesNotContainTextsOfItsOwn() {
        // Empty values are not texts, and a test tag is not shown to anyone
        val testTag = Regex("""const\s+val\s+\w*TAG\s*=\s*"[^"]*"""")

        galleryFiles.assertTrue { file ->
            stringLiterals(withoutComments(file.text).replace(testTag, "")).all { it.isBlank() }
        }
    }

    private fun withoutComments(source: String): String =
        source.replace(Regex("""/\*[\s\S]*?\*/"""), "").replace(Regex("""//[^\n]*"""), "")

    private fun stringLiterals(source: String): List<String> =
        Regex(""""((?:[^"\\]|\\.)*)"""").findAll(source).map { it.groupValues[1] }.toList()
}
