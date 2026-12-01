package com.antonio.sharedtasks.designsystem.draw

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.theme.Sizes

/** The line around a control: solid, or dashed to mark that the control is disabled. */
internal class ControlOutline(
    val color: Color,
    val dashed: Boolean,
    val width: Dp = Sizes.controlBorderWidth,
)

/** Draws [outline] inside the bounds of the element, following [shape]. Does nothing when it is null. */
internal fun Modifier.controlOutline(outline: ControlOutline?, shape: Shape): Modifier =
    if (outline == null) {
        this
    } else {
        drawWithContent {
            drawContent()
            val stroke = outline.width.toPx()
            val path = shape.toPath(Size(size.width - stroke, size.height - stroke), layoutDirection, this)
            val dashes = if (outline.dashed) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())) else null
            translate(left = stroke / 2f, top = stroke / 2f) {
                drawPath(path = path, color = outline.color, style = Stroke(width = stroke, pathEffect = dashes))
            }
        }
    }
