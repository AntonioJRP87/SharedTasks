package com.antonio.sharedtasks.domain.date

import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.DeadlineStatus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Calculates the status of this deadline at [now], as seen from [zone].
 *
 * Days are calendar days, never 24-hour spans, so daylight saving changes do not affect the result.
 */
fun Deadline.status(now: Instant, zone: TimeZone): DeadlineStatus {
    val today = now.toLocalDateTime(zone).date
    return when (this) {
        is Deadline.DayOnly -> DeadlineStatus(
            daysRemaining = today.daysUntil(date),
            isOverdue = today > date,
        )

        is Deadline.DayAndTime -> DeadlineStatus(
            daysRemaining = today.daysUntil(instant.toLocalDateTime(zone).date),
            isOverdue = now >= instant,
        )
    }
}
