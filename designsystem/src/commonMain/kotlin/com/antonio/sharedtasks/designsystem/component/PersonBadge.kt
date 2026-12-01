package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Spacing
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import sharedtasks.designsystem.generated.resources.Res
import sharedtasks.designsystem.generated.resources.ic_group
import sharedtasks.designsystem.generated.resources.persona_sin_nombre

/** The first letter of [name] in upper case, or "?" when there is none. */
internal fun initialOf(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return "?"
    // A character outside the basic plane takes two code units and must not be cut in half
    val length = if (trimmed[0].isHighSurrogate() && trimmed.length > 1) 2 else 1
    return trimmed.substring(0, length).uppercase()
}

/**
 * A person as a colored circle with their initial, or with an icon for [PersonStyle.Both]. The color
 * always comes together with the initial or the icon, never alone.
 *
 * With a name, the circle is decorative: the name is next to it as text and screen readers read that,
 * so the initial is not read as well. Pass [announceName] when there is no text next to it. Without a
 * name there is nothing to read next to the circle, so it shows "?" and is read as "Persona sin nombre".
 *
 * The circle is at least [size] and grows with the text size, staying a circle.
 */
@Composable
fun PersonBadge(
    name: String,
    style: PersonStyle,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    announceName: Boolean = false,
) {
    val tokens = AppTheme.colors.forPerson(style)
    val withoutName = name.isBlank()
    val noNameText = stringResource(Res.string.persona_sin_nombre)
    val semantics = when {
        withoutName -> Modifier.semantics { contentDescription = noNameText }
        announceName -> Modifier.semantics { contentDescription = name }
        // Decorative: nothing inside is read, because the name next to the circle is
        else -> Modifier.clearAndSetSemantics { }
    }

    Box(
        modifier = modifier
            .then(semantics)
            .clip(CircleShape)
            .background(tokens.container)
            .squareOfAtLeast(size)
            .padding(Spacing.xxs),
        contentAlignment = Alignment.Center,
    ) {
        if (style == PersonStyle.Both) {
            Image(
                painter = painterResource(Res.drawable.ic_group),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                colorFilter = ColorFilter.tint(tokens.content),
            )
        } else {
            BasicText(
                text = initialOf(name),
                style = AppTheme.type.label.copy(color = tokens.content, textAlign = TextAlign.Center),
            )
        }
    }
}

/** Makes the element a square at least [minSize] wide, so that clipping it gives a circle even when the text grows. */
private fun Modifier.squareOfAtLeast(minSize: Dp): Modifier = layout { measurable, constraints ->
    val minimum = minSize.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val side = maxOf(placeable.width, placeable.height, minimum)
    layout(side, side) {
        placeable.placeRelative((side - placeable.width) / 2, (side - placeable.height) / 2)
    }
}
