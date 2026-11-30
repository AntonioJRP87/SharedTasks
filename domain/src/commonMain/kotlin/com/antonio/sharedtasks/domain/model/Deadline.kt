package com.antonio.sharedtasks.domain.model

import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** The date by which a task must be done. */
sealed interface Deadline {

    /** A calendar day with no time of day: it expires at the end of that day. */
    data class DayOnly(val date: LocalDate) : Deadline

    /** An exact moment in time: it is overdue from that instant on, wherever the viewer is. */
    data class DayAndTime(val instant: Instant) : Deadline
}
