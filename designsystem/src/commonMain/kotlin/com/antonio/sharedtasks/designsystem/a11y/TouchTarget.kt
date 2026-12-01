package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import com.antonio.sharedtasks.designsystem.theme.Sizes

/**
 * Makes the element at least as big as the minimum touch target of the platform (48 dp on Android,
 * 44 pt on iOS), keeping its content centered. Apply it before `clickable` so that the whole
 * enlarged area reacts to touch, and lay neighbouring targets out with at least
 * [Sizes.minTouchTargetGap] between them.
 */
fun Modifier.minimumTouchTarget(): Modifier = layout { measurable, constraints ->
    val minimum = Sizes.minTouchTarget.roundToPx()
    val placeable = measurable.measure(constraints)
    val width = maxOf(placeable.width, minimum).coerceIn(constraints.minWidth, constraints.maxWidth)
    val height = maxOf(placeable.height, minimum).coerceIn(constraints.minHeight, constraints.maxHeight)
    layout(width, height) {
        placeable.placeRelative((width - placeable.width) / 2, (height - placeable.height) / 2)
    }
}
