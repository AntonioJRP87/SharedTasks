package com.antonio.sharedtasks.data.mapper

import com.antonio.sharedtasks.data.dto.DeadlineDto
import com.antonio.sharedtasks.data.dto.TaskDto
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.DoneInfo
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import com.antonio.sharedtasks.domain.result.DomainResult
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

class TaskMapperTest {

    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val created = Instant.parse("2026-12-16T10:00:00Z")

    private fun task(
        deadline: Deadline = Deadline.DayOnly(LocalDate(2027, 3, 1)),
        responsible: Responsible = Responsible.Person(ana),
        repeat: Repeat = Repeat.NONE,
        status: TaskStatus = TaskStatus.PENDING,
        done: DoneInfo? = null,
        deletedAt: Instant? = null,
    ) = Task("t1", "Boiler", deadline, responsible, repeat, status, ana, created, done, deletedAt)

    /** What Firestore hands back for a document: every server timestamp already resolved. */
    private fun stored(task: Task): TaskDto = task.toDto().copy(
        createdAt = created.toTimestamp(),
        updatedAt = created.toTimestamp(),
        doneAt = task.done?.at?.toTimestamp(),
        deletedAt = task.deletedAt?.toTimestamp(),
    )

    private fun roundTrip(task: Task): Task = (stored(task).toDomain("t1") as DomainResult.Success).value

    // Dates (FR-17)

    @Test
    fun aDayOnlyDeadlineIsStoredAsTextWithoutAnInstant() {
        val dto = task(deadline = Deadline.DayOnly(LocalDate(2027, 3, 1))).toDto()

        assertEquals(DeadlineDto(kind = "DAY", day = "2027-03-01", instant = null), dto.deadline)
    }

    @Test
    fun aDayOnlyDeadlineComesBackOnTheSameDay() {
        val original = task(deadline = Deadline.DayOnly(LocalDate(2027, 12, 31)))

        assertEquals(original, roundTrip(original))
    }

    @Test
    fun aDayAndTimeDeadlineIsStoredAsAnInstantAndComesBackExactly() {
        val instant = Instant.fromEpochSeconds(1_800_000_000, 123_000_000)
        val original = task(deadline = Deadline.DayAndTime(instant))

        val dto = original.toDto()

        assertEquals("INSTANT", dto.deadline.kind)
        assertNull(dto.deadline.day)
        assertEquals(original, roundTrip(original))
    }

    @Test
    fun aDeadlineOfAnUnknownKindOrWithItsValueMissingIsRejected() {
        val base = stored(task())

        assertEquals(
            DomainResult.Failure(DomainError.Unknown()),
            base.copy(deadline = DeadlineDto("WEEK", null, null)).toDomain("t1"),
        )
        assertEquals(
            DomainResult.Failure(DomainError.Unknown()),
            base.copy(deadline = DeadlineDto("DAY", null, null)).toDomain("t1"),
        )
        assertEquals(
            DomainResult.Failure(DomainError.Unknown()),
            base.copy(deadline = DeadlineDto("INSTANT", null, null)).toDomain("t1"),
        )
        assertEquals(
            DomainResult.Failure(DomainError.Unknown()),
            base.copy(deadline = DeadlineDto("DAY", "not-a-date", null)).toDomain("t1"),
        )
    }

    // Fields

    @Test
    fun responsibleRoundTripsForOnePersonAndForBoth() {
        assertEquals(Responsible.Person(ben), roundTrip(task(responsible = Responsible.Person(ben))).responsible)
        assertEquals(Responsible.Both, roundTrip(task(responsible = Responsible.Both)).responsible)
        assertEquals("ben", task(responsible = Responsible.Person(ben)).toDto().responsible)
        assertEquals("BOTH", task(responsible = Responsible.Both).toDto().responsible)
    }

    @Test
    fun everyRepeatAndStatusRoundTrips() {
        for (repeat in Repeat.entries) assertEquals(repeat, roundTrip(task(repeat = repeat)).repeat)
        for (status in TaskStatus.entries) {
            val done = if (status == TaskStatus.DONE) DoneInfo(ben, created) else null
            assertEquals(status, roundTrip(task(status = status, done = done)).status)
        }
    }

    @Test
    fun anUnknownStatusRepeatOrResponsibleKindIsRejected() {
        val base = stored(task())

        assertEquals(DomainResult.Failure(DomainError.Unknown()), base.copy(status = "ARCHIVED").toDomain("t1"))
        assertEquals(DomainResult.Failure(DomainError.Unknown()), base.copy(repeat = "WEEKLY").toDomain("t1"))
    }

    @Test
    fun aDoneTaskKeepsWhoDidItAndWhen() {
        val original = task(status = TaskStatus.DONE, done = DoneInfo(ben, Instant.parse("2026-12-20T08:30:00Z")))

        assertEquals(original, roundTrip(original))
    }

    @Test
    fun aDeletedTaskKeepsWhenItWasDeleted() {
        val original = task(deletedAt = Instant.parse("2026-12-17T09:00:00Z"))

        assertEquals(original, roundTrip(original))
    }

    // What gets written (FR-36, FR-23)

    @Test
    fun theDeletedAtFieldIsAlwaysWrittenEvenWhenItIsNull() {
        val index = TaskDto.serializer().descriptor.getElementIndex("deletedAt")

        assertFalse(TaskDto.serializer().descriptor.isElementOptional(index))
        assertNull(task().toDto().deletedAt)
    }

    @Test
    fun aDeletedTaskIsWrittenWithItsDeletionTime() {
        val deletedAt = Instant.parse("2026-12-17T09:00:00Z")

        assertEquals(deletedAt.toTimestamp(), task(deletedAt = deletedAt).toDto().deletedAt)
    }

    @Test
    fun aNewTaskAsksTheServerForItsCreationAndUpdateTimes() {
        val dto = task().toDto()

        assertEquals(Timestamp.ServerTimestamp, dto.createdAt)
        assertEquals(Timestamp.ServerTimestamp, dto.updatedAt)
        assertNull(dto.doneBy)
        assertNull(dto.doneAt)
    }

    @Test
    fun aTaskCreatedAlreadyDoneAsksTheServerForTheDoneTime() {
        val dto = task(status = TaskStatus.DONE, done = DoneInfo(ben, created)).toDto()

        assertEquals("ben", dto.doneBy)
        assertEquals(Timestamp.ServerTimestamp, dto.doneAt)
    }

    @Test
    fun aDocumentWithoutACreationTimeIsRejected() {
        val dto = stored(task()).copy(createdAt = null)

        assertIs<DomainResult.Failure>(dto.toDomain("t1"))
    }

    @Test
    fun theTaskIdComesFromTheDocumentId() {
        val result = stored(task()).toDomain("doc-42") as DomainResult.Success

        assertEquals("doc-42", result.value.id)
    }

    // Timestamps

    @Test
    fun instantsAndTimestampsConvertBothWaysWithoutLosingPrecision() {
        val instant = Instant.fromEpochSeconds(1_800_000_000, 999_999_999)

        assertEquals(instant, instant.toTimestamp().toInstant())
    }
}
