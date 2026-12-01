package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import com.antonio.sharedtasks.designsystem.draw.toPath
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Sizes

/**
 * Draws the visible focus indicator while the element has focus: a 3 dp outline in the primary
 * color, 2 dp away from the element. The outline follows [shape], which should be the element's own.
 *
 * Apply it before `focusable()` or `clickable()` so that it can see the focus state. When the
 * element that receives the focus is bigger than the one that must show the ring (for example, a
 * touch target around a small switch), use the overload that takes the focus state instead.
 */
@Composable
fun Modifier.focusRing(shape: Shape = RectangleShape): Modifier {
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .focusRing(visible = focused, shape = shape)
}

/**
 * Draws the focus ring while [visible] is true, around the bounds of this element. The ring is in
 * the primary color unless [color] says otherwise, which is needed on dark surfaces where the
 * primary color does not stand out enough.
 */
@Composable
fun Modifier.focusRing(
    visible: Boolean,
    shape: Shape = RectangleShape,
    color: Color = AppTheme.colors.primary,
): Modifier {
    return drawWithContent {
        drawContent()
        if (visible) drawFocusRing(shape, color)
    }
}

private fun DrawScope.drawFocusRing(shape: Shape, color: Color) {
    val stroke = Sizes.focusOutline.toPx()
    // The stroke is centered on its path: half of it goes beyond the gap
    val growth = Sizes.focusGap.toPx() + stroke / 2f
    val ringSize = Size(size.width + 2f * growth, size.height + 2f * growth)
    val path = shape.toPath(ringSize, layoutDirection, this)
    translate(left = -growth, top = -growth) {
        drawPath(path = path, color = color, style = Stroke(width = stroke))
    }
}
