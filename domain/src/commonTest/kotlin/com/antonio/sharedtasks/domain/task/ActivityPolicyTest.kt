package com.antonio.sharedtasks.domain.task

import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.ActivityKind
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ActivityPolicyTest {

    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val now = Instant.parse("2026-12-16T10:00:00Z")

    private val original = Task(
        id = "t1",
        title = "Boiler",
        deadline = Deadline.DayOnly(LocalDate(2026, 12, 20)),
        responsible = Responsible.Person(ana),
        repeat = Repeat.NONE,
        status = TaskStatus.PENDING,
        createdBy = ana,
        createdAt = Instant.parse("2026-01-01T00:00:00Z"),
    )

    private fun entries(new: Task) =
        ActivityPolicy.entriesForEdit(original, new, by = ben, now = now) { kind -> "id-${kind.name}" }

    @Test
    fun changingOnlyTheTitleWritesNoLine() {
        assertEquals(emptyList(), entries(original.copy(title = "Boiler service")))
    }

    @Test
    fun changingTheDateWritesADateChangedLine() {
        val lines = entries(original.copy(deadline = Deadline.DayOnly(LocalDate(2026, 12, 28))))

        assertEquals(
            listOf(ActivityEntry("id-DATE_CHANGED", ActivityKind.DATE_CHANGED, ben, now, "2026-12-28")),
            lines,
        )
    }

    @Test
    fun changingTheResponsibleWritesAReassignedLine() {
        val lines = entries(original.copy(responsible = Responsible.Both))

        assertEquals(
            listOf(ActivityEntry("id-REASSIGNED", ActivityKind.REASSIGNED, ben, now, "BOTH")),
            lines,
        )
    }

    @Test
    fun changingTitleDateAndResponsibleTogetherWritesOneLineForEachOfTheLastTwo() {
        val lines = entries(
            original.copy(
                title = "Other",
                deadline = Deadline.DayOnly(LocalDate(2026, 12, 28)),
                responsible = Responsible.Person(ben),
            ),
        )

        assertEquals(listOf(ActivityKind.DATE_CHANGED, ActivityKind.REASSIGNED), lines.map { it.kind })
    }

    @Test
    fun changingRepeatOrStatusWritesNoLine() {
        assertEquals(emptyList(), entries(original.copy(repeat = Repeat.MONTHLY, status = TaskStatus.POSTPONED)))
    }

    @Test
    fun activityIsShownInChronologicalOrder() {
        fun at(id: String, iso: String) = ActivityEntry(id, ActivityKind.NOTICE_SENT, null, Instant.parse(iso))

        val sorted = ActivityPolicy.chronological(
            listOf(
                at("c", "2026-12-03T10:00:00Z"),
                at("a", "2026-12-01T10:00:00Z"),
                at("b2", "2026-12-02T10:00:00Z"),
                at("b1", "2026-12-02T10:00:00Z"),
            ),
        )

        assertEquals(listOf("a", "b1", "b2", "c"), sorted.map { it.id })
    }
}
