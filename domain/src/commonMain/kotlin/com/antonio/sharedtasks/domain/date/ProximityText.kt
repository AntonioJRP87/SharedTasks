package com.antonio.sharedtasks.domain.date

import com.antonio.sharedtasks.domain.model.DeadlineStatus

/**
 * Spanish text saying how close, or how late, a deadline is, always in calendar days:
 * never hours or minutes, even when the deadline has a time of day.
 *
 * Only on the due day (0 days) does [DeadlineStatus.isOverdue] matter; any other case depends on the days alone.
 */
fun DeadlineStatus.proximityText(): String = when {
    daysRemaining >= 2 -> "vence en $daysRemaining días"
    daysRemaining == 1 -> "vence mañana"
    daysRemaining == 0 -> if (isOverdue) "vencida hoy" else "vence hoy"
    daysRemaining == -1 -> "vencida ayer"
    else -> "vencida hace ${-daysRemaining} días"
}
