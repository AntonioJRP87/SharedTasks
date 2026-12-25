package com.antonio.sharedtasks.domain.household

import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.ActivityKind
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.DoneInfo
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class LinkPolicyTest {

    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val at = Instant.parse("2026-12-16T10:00:00Z")

    private fun task(id: String, responsible: Responsible, createdBy: PersonId = ana, done: DoneInfo? = null) = Task(
        id = id,
        title = "Task $id",
        deadline = Deadline.DayOnly(LocalDate(2027, 1, 10)),
        responsible = responsible,
        repeat = Repeat.NONE,
        status = if (done != null) TaskStatus.DONE else TaskStatus.PENDING,
        createdBy = createdBy,
        createdAt = at,
        done = done,
    )

    private fun line(id: String, by: PersonId?, detail: String? = null, kind: ActivityKind = ActivityKind.CREATED) =
        ActivityEntry(id, kind, by, at, detail)

    private fun record(id: String, responsible: Responsible, createdBy: PersonId = ana, done: DoneInfo? = null) =
        TaskRecord(task(id, responsible, createdBy, done), listOf(line("act-$id", createdBy)))

    private fun home(owner: PersonId, vararg tasks: TaskRecord) =
        HouseholdContent(Household(owner.value, listOf(owner)), tasks.toList())

    private val couple = HouseholdContent(
        Household("couple", listOf(ana, ben)),
        listOf(
            record("a1", Responsible.Person(ana)),
            record("b1", Responsible.Person(ben), createdBy = ben),
            record("both-pending", Responsible.Both),
            record("both-done", Responsible.Both, done = DoneInfo(ben, at)),
        ),
    )

    private fun <T> ok(result: DomainResult<T>): T = (result as DomainResult.Success).value

    // Link (FR-9, FR-11)

    @Test
    fun linkingGathersTheTasksOfBothPeopleInOneHouseholdOfTwoKeepingTheirResponsible() {
        val owner = home(ana, record("a1", Responsible.Person(ana)))
        val requester = home(ben, record("b1", Responsible.Person(ben), createdBy = ben))

        val linked = ok(LinkPolicy.link(owner, requester, newHouseholdId = "new"))

        assertEquals(Household("new", listOf(ana, ben)), linked.household)
        assertEquals(owner.tasks + requester.tasks, linked.tasks)
    }

    @Test
    fun linkingKeepsDoneTasksAndTheirActivity() {
        val owner = home(ana, record("a1", Responsible.Person(ana), done = DoneInfo(ana, at)))
        val requester = home(ben)

        val linked = ok(LinkPolicy.link(owner, requester, "new"))

        assertEquals(owner.tasks, linked.tasks)
        assertEquals(listOf(line("act-a1", ana)), linked.tasks.single().activity)
    }

    @Test
    fun linkingWorksWhenOneOrBothHaveNoTasks() {
        assertEquals(1, ok(LinkPolicy.link(home(ana, record("a1", Responsible.Both)), home(ben), "n")).tasks.size)
        assertEquals(emptyList(), ok(LinkPolicy.link(home(ana), home(ben), "n")).tasks)
    }

    @Test
    fun linkingIsNotPossibleWhenEitherHouseholdAlreadyHasTwoPeople() {
        val failure = DomainResult.Failure(DomainError.LinkNotPossible)

        assertEquals(failure, LinkPolicy.link(couple, home(PersonId("cy")), "n"))
        assertEquals(failure, LinkPolicy.link(home(PersonId("cy")), couple, "n"))
    }

    @Test
    fun linkingAPersonWithThemselvesIsNotPossible() {
        assertEquals(DomainResult.Failure(DomainError.LinkNotPossible), LinkPolicy.link(home(ana), home(ana), "n"))
    }

    // Unlink (FR-12)

    @Test
    fun unlinkingLeavesEachPersonWithTheirOwnTasks() {
        val result = ok(LinkPolicy.unlink(couple) { "home-${it.value}" })

        val forAna = result.getValue(ana)
        val forBen = result.getValue(ben)
        assertEquals(Household("home-ana", listOf(ana)), forAna.household)
        assertEquals(Household("home-ben", listOf(ben)), forBen.household)
        assertTrue(forAna.tasks.any { it.task.id == "a1" })
        assertTrue(forAna.tasks.none { it.task.id == "b1" })
        assertTrue(forBen.tasks.any { it.task.id == "b1" })
        assertTrue(forBen.tasks.none { it.task.id == "a1" })
    }

    @Test
    fun unlinkingGivesEachPersonACopyOfTheTasksOfBothWithThemAsTheOnlyResponsible() {
        val result = ok(LinkPolicy.unlink(couple) { "home-${it.value}" })

        for (person in listOf(ana, ben)) {
            val copies = result.getValue(person).tasks.filter { it.task.id.startsWith("both") }
            assertEquals(listOf("both-done", "both-pending"), copies.map { it.task.id }.sorted())
            assertTrue(copies.all { it.task.responsible == Responsible.Person(person) })
        }
    }

    @Test
    fun unlinkingKeepsTheHistoryAndTheActivityOfTheCopies() {
        val result = ok(LinkPolicy.unlink(couple) { "home-${it.value}" })

        val done = result.getValue(ana).tasks.single { it.task.id == "both-done" }
        assertEquals(TaskStatus.DONE, done.task.status)
        assertEquals(DoneInfo(ben, at), done.task.done)
        assertEquals(listOf(line("act-both-done", ana)), done.activity)
    }

    @Test
    fun unlinkingAHouseholdOfOnePersonIsNotPossible() {
        assertEquals(
            DomainResult.Failure(DomainError.LinkNotPossible),
            LinkPolicy.unlink(home(ana)) { it.value },
        )
    }

    // Account deletion (FR-40, FR-41)

    @Test
    fun deletingAnAccountLeavesThePartnerWithTheirTasksAndACopyOfThoseOfBoth() {
        val partner = ok(LinkPolicy.afterAccountDeleted(couple, leaving = ana, newHouseholdId = "after"))!!

        assertEquals(Household("after", listOf(ben)), partner.household)
        assertEquals(listOf("b1", "both-done", "both-pending"), partner.tasks.map { it.task.id }.sorted())
        assertTrue(partner.tasks.all { it.task.responsible == Responsible.Person(ben) })
    }

    @Test
    fun deletingAnAccountRemovesTheTasksOfWhichTheLeavingPersonWasTheOnlyResponsible() {
        val partner = ok(LinkPolicy.afterAccountDeleted(couple, leaving = ana, newHouseholdId = "after"))!!

        assertTrue(partner.tasks.none { it.task.id == "a1" })
    }

    @Test
    fun deletingAnAccountReplacesTheLeavingPersonInWhatIsKept() {
        val partner = ok(LinkPolicy.afterAccountDeleted(couple, leaving = ben, newHouseholdId = "after"))!!
        // Ana stays. Ben created b1 (dropped) and did "both-done"; the rest was created by Ana.
        val done = partner.tasks.single { it.task.id == "both-done" }

        assertEquals(PersonId.REMOVED, done.task.done?.by)
        assertEquals(ana, done.task.createdBy)
        assertTrue(partner.tasks.flatMap { it.activity }.none { it.by == ben })
    }

    @Test
    fun deletingAnAccountAlsoRemovesTheLeavingPersonFromTheActivityLinesAndTheirDetail() {
        val content = HouseholdContent(
            Household("couple", listOf(ana, ben)),
            listOf(
                TaskRecord(
                    task("x", Responsible.Both, createdBy = ben),
                    listOf(
                        line("l1", ben),
                        line("l2", ana, detail = ben.value, kind = ActivityKind.REASSIGNED),
                    ),
                ),
            ),
        )

        val partner = ok(LinkPolicy.afterAccountDeleted(content, leaving = ben, newHouseholdId = "after"))!!
        val record = partner.tasks.single()

        assertEquals(PersonId.REMOVED, record.task.createdBy)
        assertEquals(PersonId.REMOVED, record.activity[0].by)
        assertEquals(null, record.activity[1].detail)
        assertEquals(ana, record.activity[1].by)
    }

    @Test
    fun deletingTheAccountOfSomeoneWhoIsAloneLeavesNothing() {
        assertEquals(DomainResult.Success(null), LinkPolicy.afterAccountDeleted(home(ana), leaving = ana, newHouseholdId = "x"))
    }

    @Test
    fun deletingTheAccountOfSomeoneWhoIsNotInTheHouseholdIsNotPossible() {
        assertEquals(
            DomainResult.Failure(DomainError.LinkNotPossible),
            LinkPolicy.afterAccountDeleted(couple, leaving = PersonId("stranger"), newHouseholdId = "x"),
        )
    }

    // Deleted tasks are not carried over (FR-30)

    private fun deleted(id: String, responsible: Responsible, deletedAt: Instant = at) =
        TaskRecord(task(id, responsible).copy(deletedAt = deletedAt), listOf(line("act-$id", ana)))

    @Test
    fun linkingDoesNotCarryOverATaskDeletedInsideItsUndoWindow() {
        val owner = home(ana, record("a1", Responsible.Person(ana)), deleted("a-gone", Responsible.Person(ana)))
        val requester = home(ben, deleted("b-gone", Responsible.Person(ben)))

        val linked = ok(LinkPolicy.link(owner, requester, "new"))

        assertEquals(listOf("a1"), linked.tasks.map { it.task.id })
    }

    @Test
    fun linkingDoesNotCarryOverATaskDeletedLongAgoThatIsAwaitingThePurge() {
        val owner = home(ana, deleted("old", Responsible.Person(ana), deletedAt = Instant.parse("2026-01-01T00:00:00Z")))

        assertEquals(emptyList(), ok(LinkPolicy.link(owner, home(ben), "new")).tasks)
    }

    @Test
    fun unlinkingDoesNotCopyDeletedTasksToAnyone() {
        val withDeleted = couple.copy(
            tasks = couple.tasks + deleted("a-gone", Responsible.Person(ana)) + deleted("both-gone", Responsible.Both),
        )

        val result = ok(LinkPolicy.unlink(withDeleted) { "home-${it.value}" })

        for (person in listOf(ana, ben)) assertTrue(result.getValue(person).tasks.none { it.task.deletedAt != null })
    }

    @Test
    fun deletingAnAccountDoesNotKeepDeletedTasks() {
        val withDeleted = couple.copy(tasks = couple.tasks + deleted("b-gone", Responsible.Person(ben)) + deleted("both-gone", Responsible.Both))

        val kept = ok(LinkPolicy.afterAccountDeleted(withDeleted, leaving = ana, newHouseholdId = "after"))!!

        assertTrue(kept.tasks.none { it.task.deletedAt != null })
    }

    // Tasks with the same id in both households (FR-14)

    private fun ids(content: HouseholdContent) = content.tasks.map { it.task.id }

    @Test
    fun twoTasksWithTheSameIdAreBothKeptTheSecondOneWithTheOwnerOfItInItsId() {
        val owner = home(ana, record("t1", Responsible.Person(ana)))
        val requester = home(ben, record("t1", Responsible.Person(ben), createdBy = ben))

        val linked = ok(LinkPolicy.link(owner, requester, "new"))

        assertEquals(listOf("t1", "t1-ben"), ids(linked))
        assertEquals(Responsible.Person(ana), linked.tasks[0].task.responsible)
        assertEquals(Responsible.Person(ben), linked.tasks[1].task.responsible)
        assertEquals(owner.tasks[0].activity, linked.tasks[0].activity)
        assertEquals(requester.tasks[0].activity, linked.tasks[1].activity)
    }

    @Test
    fun theFirstHouseholdKeepsItsIdsEvenWhenTheOtherOneIsTheOneThatCollides() {
        val owner = home(ana, record("t1", Responsible.Person(ana)), record("t2", Responsible.Person(ana)))
        val requester = home(ben, record("t1", Responsible.Person(ben)))

        assertEquals(listOf("t1", "t2", "t1-ben"), ids(ok(LinkPolicy.link(owner, requester, "new"))))
    }

    @Test
    fun whenOneIdCollidesAllTheTasksOfThatHouseholdTakeTheSuffix() {
        val owner = home(ana, record("t1", Responsible.Person(ana)))
        val requester = home(ben, record("t1", Responsible.Person(ben)), record("t2", Responsible.Person(ben)))

        assertEquals(listOf("t1", "t1-ben", "t2-ben"), ids(ok(LinkPolicy.link(owner, requester, "new"))))
    }

    @Test
    fun aRepeatingSeriesStaysTogetherUnderTheSameRoot() {
        val owner = home(ana, record("x__3", Responsible.Person(ana)))
        val requester = home(ben, record("x__1", Responsible.Person(ben)), record("x__2", Responsible.Person(ben)))

        assertEquals(listOf("x__3", "x-ben__1", "x-ben__2"), ids(ok(LinkPolicy.link(owner, requester, "new"))))
    }

    @Test
    fun aRootThatIsTheWholeIdCollidesWithItsOwnSeries() {
        val owner = home(ana, record("x", Responsible.Person(ana)))
        val requester = home(ben, record("x__4", Responsible.Person(ben)))

        assertEquals(listOf("x", "x-ben__4"), ids(ok(LinkPolicy.link(owner, requester, "new"))))
    }

    @Test
    fun tasksOfTheSameHouseholdSharingARootDoNotCollideAmongThemselves() {
        val owner = home(ana, record("x", Responsible.Person(ana)), record("x__1", Responsible.Person(ana)))
        val requester = home(ben, record("y", Responsible.Person(ben)))

        assertEquals(listOf("x", "x__1", "y"), ids(ok(LinkPolicy.link(owner, requester, "new"))))
    }

    @Test
    fun aDeletedTaskDoesNotMakeTheOtherOneChangeItsId() {
        val owner = home(ana, deleted("t1", Responsible.Person(ana)))
        val requester = home(ben, record("t1", Responsible.Person(ben)))

        assertEquals(listOf("t1"), ids(ok(LinkPolicy.link(owner, requester, "new"))))
    }

    @Test
    fun theIdsAfterTheSuffixAreAllDifferent() {
        val owner = home(ana, record("t1", Responsible.Person(ana)), record("t1__1", Responsible.Person(ana)))
        val requester = home(ben, record("t1", Responsible.Person(ben)), record("t1__1", Responsible.Person(ben)))

        val all = ids(ok(LinkPolicy.link(owner, requester, "new")))

        assertEquals(4, all.toSet().size)
    }

    @Test
    fun aSuffixThatIsNotOnlyDigitsIsNotASeries() {
        val owner = home(ana, record("x", Responsible.Person(ana)))
        val requester = home(ben, record("x__1a", Responsible.Person(ben)), record("x__", Responsible.Person(ben)))

        assertEquals(listOf("x", "x__1a", "x__"), ids(ok(LinkPolicy.link(owner, requester, "new"))))
    }
}
