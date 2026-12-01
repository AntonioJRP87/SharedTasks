package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.round

/** WCAG 2.2 minimum for text (AA). */
internal const val TEXT_MIN = 4.5

/** WCAG 2.2 minimum for large text and user interface elements. */
internal const val UI_MIN = 3.0

/**
 * A foreground/background pair of the design kit's contrast table.
 * [documentedRatio] is the ratio written in design/tokens/contrastes.md.
 */
internal data class ContrastCase(
    val name: String,
    val foreground: Color,
    val background: Color,
    val minimum: Double,
    val documentedRatio: Double,
)

/** Returns one message per case below its minimum, naming the pair and its actual ratio. */
internal fun contrastFailures(cases: List<ContrastCase>): List<String> = cases.mapNotNull { case ->
    val ratio = contrastRatio(case.foreground, case.background)
    if (ratio < case.minimum) "${case.name}: ${formatRatio(ratio)}:1 (minimum ${case.minimum}:1)" else null
}

internal fun formatRatio(ratio: Double): String = (round(ratio * 100) / 100).toString()
