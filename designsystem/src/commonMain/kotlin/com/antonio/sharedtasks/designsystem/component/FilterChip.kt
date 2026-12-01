package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.a11y.focusRing
import com.antonio.sharedtasks.designsystem.a11y.minimumTouchTarget
import com.antonio.sharedtasks.designsystem.draw.ControlOutline
import com.antonio.sharedtasks.designsystem.draw.controlOutline
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Radius
import com.antonio.sharedtasks.designsystem.theme.Sizes
import com.antonio.sharedtasks.designsystem.theme.Spacing

/** Where a chip is inside its group, so that screen readers can say "1 of 4". */
data class ChipPosition(val index: Int, val count: Int)

/**
 * A filter option. The selected chip is filled with the primary color and shows a check mark, so
 * its state is visible without relying on color. It is announced as a selectable option.
 *
 * What the chip looks like is smaller than its touch target, which is at least the minimum size.
 */
@Composable
fun FilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    position: ChipPosition? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val colors = AppTheme.colors
    val shape = Radius.button
    val container = when {
        selected -> colors.primary
        pressed -> colors.border
        else -> colors.surface
    }
    val content = if (selected) colors.onPrimary else colors.text
    val outline = if (selected) null else ControlOutline(colors.controlBorder, dashed = false)

    Box(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .then(
                if (position == null) {
                    Modifier
                } else {
                    Modifier.semantics {
                        collectionItemInfo = CollectionItemInfo(
                            rowIndex = 0,
                            rowSpan = 1,
                            columnIndex = position.index,
                            columnSpan = 1,
                        )
                    }
                },
            )
            .minimumTouchTarget()
            .focusRing(visible = focused, shape = shape)
            .clip(shape)
            .background(container)
            .controlOutline(outline, shape)
            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            if (selected) CheckMark(color = content, size = 16.dp)
            BasicText(
                text = text,
                style = AppTheme.type.secondary.copy(
                    color = content,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                ),
            )
        }
    }
}

/**
 * A row of filter chips of which exactly one is selected. The chips wrap onto more rows when there
 * is not enough width, which is what happens with large text. The group is announced with
 * [groupLabel] and each chip knows its position in it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> FilterChipGroup(
    options: List<T>,
    selected: T,
    onSelected: (T) -> Unit,
    optionText: (T) -> String,
    groupLabel: String,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier
            .selectableGroup()
            .semantics {
                collectionInfo = CollectionInfo(rowCount = 1, columnCount = options.size)
                contentDescription = groupLabel
            },
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Sizes.minTouchTargetGap),
    ) {
        options.forEachIndexed { index, option ->
            FilterChip(
                text = optionText(option),
                selected = option == selected,
                onClick = { onSelected(option) },
                position = ChipPosition(index = index, count = options.size),
            )
        }
    }
}
