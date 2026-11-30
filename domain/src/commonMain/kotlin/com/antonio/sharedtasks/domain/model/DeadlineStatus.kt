package com.antonio.sharedtasks.domain.model

/**
 * How a [Deadline] stands at a given moment.
 *
 * [daysRemaining] is in calendar days: 0 on the due day, positive before it, negative after it.
 * [isOverdue] is a separate flag and cannot be deduced from the sign of [daysRemaining].
 */
data class DeadlineStatus(
    val daysRemaining: Int,
    val isOverdue: Boolean,
)
