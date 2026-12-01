package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/*
 * Type scale from design/tokens/typography.json. Property names are the English counterparts of the
 * kit's Spanish style names: screenTitle = titulo-pantalla, sheetTitle = titulo-hoja,
 * sectionTitle = titulo-seccion, cardTitle = titulo-tarjeta (also button text), body = cuerpo,
 * secondary = secundario, label = etiqueta (the smallest text of the app, 14sp).
 */
@Immutable
data class AppTypography(
    val screenTitle: TextStyle,
    val sheetTitle: TextStyle,
    val sectionTitle: TextStyle,
    val cardTitle: TextStyle,
    val body: TextStyle,
    val secondary: TextStyle,
    val label: TextStyle,
)

/** Sizes are in sp so that they follow the text size chosen in the system. Never use dp for text. */
fun appTypography(family: FontFamily) = AppTypography(
    screenTitle = style(family, FontWeight.Bold, size = 28, lineHeight = 35),
    sheetTitle = style(family, FontWeight.Bold, size = 22, lineHeight = 29),
    sectionTitle = style(family, FontWeight.Bold, size = 20, lineHeight = 26),
    cardTitle = style(family, FontWeight.Bold, size = 17, lineHeight = 23),
    body = style(family, FontWeight.Normal, size = 16, lineHeight = 24),
    secondary = style(family, FontWeight.Normal, size = 15, lineHeight = 21),
    label = style(family, FontWeight.Bold, size = 14, lineHeight = 20),
)

private fun style(family: FontFamily, weight: FontWeight, size: Int, lineHeight: Int) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
)

internal val LocalAppTypography = staticCompositionLocalOf { appTypography(FontFamily.Default) }
