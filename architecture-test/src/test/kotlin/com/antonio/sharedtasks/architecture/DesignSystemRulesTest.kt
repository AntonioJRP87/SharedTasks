package com.antonio.sharedtasks.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.ext.list.withPackage
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test
import kotlin.test.assertEquals

/** Rules of spec 003: what the design system exposes and what its components are not allowed to contain. */
class DesignSystemRulesTest {

    private val componentPackage = "com.antonio.sharedtasks.designsystem.component"

    private val componentFiles
        get() = Konsist.scopeFromProduction().files.withPackage("$componentPackage..")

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

    private fun withoutComments(source: String): String =
        source.replace(Regex("""/\*[\s\S]*?\*/"""), "").replace(Regex("""//[^\n]*"""), "")

    private fun stringLiterals(source: String): List<String> =
        Regex(""""((?:[^"\\]|\\.)*)"""").findAll(source).map { it.groupValues[1] }.toList()
}
