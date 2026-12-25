package com.antonio.sharedtasks.domain.task

/** The most tasks a household can have at once, not counting deleted ones (spec 006, FR-12). */
object TaskCap {
    const val MAX_TASKS_PER_HOUSEHOLD = 500

    /** Whether one more task fits in a household that has [visibleCount] tasks now. */
    fun canAdd(visibleCount: Int): Boolean = visibleCount < MAX_TASKS_PER_HOUSEHOLD
}
