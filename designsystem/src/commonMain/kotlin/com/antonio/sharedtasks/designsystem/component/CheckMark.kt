package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/**
 * A check mark drawn as two rounded strokes. Used where a state must be visible without relying on
 * color alone. It is decorative: the state is announced through the semantics of the component.
 */
@Composable
internal fun CheckMark(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.18f, this@Canvas.size.height * 0.52f)
            lineTo(this@Canvas.size.width * 0.42f, this@Canvas.size.height * 0.74f)
            lineTo(this@Canvas.size.width * 0.82f, this@Canvas.size.height * 0.28f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = this.size.width * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
