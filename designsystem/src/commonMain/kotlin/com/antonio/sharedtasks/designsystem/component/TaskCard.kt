package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.antonio.sharedtasks.designsystem.a11y.focusRing
import com.antonio.sharedtasks.designsystem.draw.ControlOutline
import com.antonio.sharedtasks.designsystem.draw.controlOutline
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Radius
import com.antonio.sharedtasks.designsystem.theme.Spacing

/**
 * A task in a list: its title, its date already written in words, who is responsible and its state.
 *
 * Screen readers read it as a single button. What they say is [description], because it includes
 * words that are not on screen ("Responsable: ...") and those come from the catalog of texts, which
 * is something the screen knows and this component does not.
 *
 * The title is never cut with an ellipsis: with large text the card just grows. [responsible] is the
 * place for the person identifier. The card is at least as tall as its content and has a focus ring.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
    title: String,
    dateText: String,
    status: StatusKind,
    statusText: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    responsible: @Composable () -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val colors = AppTheme.colors
    val shape = Radius.card

    Column(
        modifier = modifier
            .focusRing(visible = focused, shape = shape)
            .clip(shape)
            .background(if (pressed) colors.border else colors.surface)
            .controlOutline(ControlOutline(colors.border, dashed = false), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        BasicText(text = title, style = AppTheme.type.cardTitle.copy(color = colors.text))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            BasicText(text = dateText, style = AppTheme.type.secondary.copy(color = colors.textSecondary))
            responsible()
        }
        StatusLabel(kind = status, text = statusText)
    }
}
