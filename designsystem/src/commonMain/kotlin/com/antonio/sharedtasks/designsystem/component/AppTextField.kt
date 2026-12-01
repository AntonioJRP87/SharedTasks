package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.a11y.focusRing
import com.antonio.sharedtasks.designsystem.draw.ControlOutline
import com.antonio.sharedtasks.designsystem.draw.controlOutline
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Radius
import com.antonio.sharedtasks.designsystem.theme.Sizes
import com.antonio.sharedtasks.designsystem.theme.Spacing
import org.jetbrains.compose.resources.painterResource
import sharedtasks.designsystem.generated.resources.Res
import sharedtasks.designsystem.generated.resources.ic_error_outline

/**
 * A text field with its label always visible above it, an optional help text and an optional error.
 *
 * An error is shown with a red border, an icon and the message, never with color alone. Screen readers
 * get the label as the name of the field, the error as its error and the help as its description. A
 * disabled field has no fill and a dashed border; say why it is disabled in [helper].
 *
 * The field is at least as tall as the kit asks for and grows with its text. The messages wrap, so
 * nothing is cut when the text size is raised.
 */
@Composable
fun AppTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    helper: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
) {
    val colors = AppTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = Radius.field
    val outline = when {
        !enabled -> ControlOutline(colors.controlBorder, dashed = true)
        error != null -> ControlOutline(colors.destructive, dashed = false, width = Sizes.controlBorderWidth * 2)
        else -> ControlOutline(colors.controlBorder, dashed = false)
    }
    val fill = if (enabled) colors.surface else Color.Transparent
    val textColor = if (enabled) colors.text else colors.controlBorder

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        BasicText(
            text = label,
            style = AppTheme.type.body.copy(color = colors.text, fontWeight = FontWeight.Bold),
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRing(visible = focused, shape = shape)
                .clip(shape)
                .background(fill)
                .controlOutline(outline, shape)
                .semantics {
                    contentDescription = label
                    if (error != null) error(error)
                    if (helper != null) stateDescription = helper
                },
            enabled = enabled,
            singleLine = singleLine,
            textStyle = AppTheme.type.body.copy(color = textColor),
            cursorBrush = SolidColor(colors.primary),
            interactionSource = interactionSource,
            decorationBox = { innerTextField ->
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .heightIn(min = Sizes.fieldHeight)
                        .padding(horizontal = Spacing.m, vertical = Spacing.xs),
                    contentAlignment = Alignment.CenterStart,
                ) { innerTextField() }
            },
        )
        if (helper != null) {
            BasicText(text = helper, style = AppTheme.type.secondary.copy(color = colors.textSecondary))
        }
        if (error != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Image(
                    painter = painterResource(Res.drawable.ic_error_outline),
                    // Decorative: the message next to it says it all
                    contentDescription = null,
                    modifier = Modifier.padding(top = 2.dp).size(16.dp),
                    colorFilter = ColorFilter.tint(colors.overdue.text),
                )
                BasicText(text = error, style = AppTheme.type.secondary.copy(color = colors.overdue.text))
            }
        }
    }
}
