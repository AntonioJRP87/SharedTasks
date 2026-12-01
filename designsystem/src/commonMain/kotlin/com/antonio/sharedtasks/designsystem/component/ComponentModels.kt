package com.antonio.sharedtasks.designsystem.component

import com.antonio.sharedtasks.designsystem.theme.AppColors
import com.antonio.sharedtasks.designsystem.theme.PersonColors
import com.antonio.sharedtasks.designsystem.theme.StatusColors
import org.jetbrains.compose.resources.DrawableResource
import sharedtasks.designsystem.generated.resources.Res
import sharedtasks.designsystem.generated.resources.ic_check
import sharedtasks.designsystem.generated.resources.ic_error_outline
import sharedtasks.designsystem.generated.resources.ic_schedule
import sharedtasks.designsystem.generated.resources.ic_update

/**
 * The state of a task as the design system shows it. It is the design system's own type, so that it
 * does not depend on the domain: the presentation layer converts the state of the task into this one.
 */
enum class StatusKind { Pending, Postponed, Overdue, Done }

internal fun AppColors.forStatus(kind: StatusKind): StatusColors = when (kind) {
    StatusKind.Pending -> pending
    StatusKind.Postponed -> postponed
    StatusKind.Overdue -> overdue
    StatusKind.Done -> done
}

internal fun statusIcon(kind: StatusKind): DrawableResource = when (kind) {
    StatusKind.Pending -> Res.drawable.ic_schedule
    StatusKind.Postponed -> Res.drawable.ic_update
    StatusKind.Overdue -> Res.drawable.ic_error_outline
    StatusKind.Done -> Res.drawable.ic_check
}

/** The color a person is shown with, or "Both" when a task belongs to the two people. */
enum class PersonStyle { Purple, Tile, Teal, Graphite, Both }

internal fun AppColors.forPerson(style: PersonStyle): PersonColors = when (style) {
    PersonStyle.Purple -> personPurple
    PersonStyle.Tile -> personTile
    PersonStyle.Teal -> personTeal
    PersonStyle.Graphite -> personGraphite
    PersonStyle.Both -> personBoth
}
