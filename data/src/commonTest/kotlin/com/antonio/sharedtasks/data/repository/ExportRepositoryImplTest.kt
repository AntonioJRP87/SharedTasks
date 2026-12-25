package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.dto.DeviceDto
import com.antonio.sharedtasks.data.dto.HouseholdDto
import com.antonio.sharedtasks.data.dto.InviteDto
import com.antonio.sharedtasks.data.dto.PreferencesDto
import com.antonio.sharedtasks.data.dto.ProfileDto
import com.antonio.sharedtasks.data.fake.FakeCurrentUser
import com.antonio.sharedtasks.data.fake.FakeHouseholdIdProvider
import com.antonio.sharedtasks.data.fake.FakeHouseholdSource
import com.antonio.sharedtasks.data.fake.FakeTaskSource
import com.antonio.sharedtasks.data.fake.FakeUserSource
import com.antonio.sharedtasks.data.fake.runTest
import com.antonio.sharedtasks.data.mapper.toDto
import com.antonio.sharedtasks.data.mapper.toTimestamp
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import com.antonio.sharedtasks.domain.result.DomainResult
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class ExportRepositoryImplTest {

    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val at = Instant.parse("2026-12-16T10:00:00Z")

    private val users = FakeUserSource()
    private val households = FakeHouseholdSource()
    private val tasks = FakeTaskSource()
    private val householdId = FakeHouseholdIdProvider("h1")

    private fun repo() = ExportRepositoryImpl(users, households, tasks, householdId, FakeCurrentUser(ana))

    private fun task(id: String, responsible: Responsible) = Task(
        id,
        "Task $id",
        Deadline.DayOnly(LocalDate(2027, 1, 10)),
        responsible,
        Repeat.NONE,
        TaskStatus.PENDING,
        ana,
        at,
    )

    private fun seedTask(task: Task) = tasks.seed("h1", task.id, task.toDto().copy(createdAt = at.toTimestamp(), updatedAt = at.toTimestamp()))

    init {
        households.households["h1"] = HouseholdDto(listOf("ana", "ben"))
        users.profiles["ana"] = ProfileDto("Ana", "TEAL")
        users.profiles["ben"] = ProfileDto("Ben", "PURPLE")
        users.preferences["ana"] = PreferencesDto(true, "09:00", null, null, "short")
        users.preferences["ben"] = PreferencesDto(false, "21:00", null, null, "long")
        users.devices["ana"] = mutableMapOf("d1" to DeviceDto("tok-ana", "ANDROID", at.toTimestamp()))
        users.devices["ben"] = mutableMapOf("d9" to DeviceDto("tok-ben", "IOS", at.toTimestamp()))
        users.invites["ana"] = InviteDto("CODE0001", at.toTimestamp())
        seedTask(task("mine", Responsible.Person(ana)))
        seedTask(task("his", Responsible.Person(ben)))
        seedTask(task("ours", Responsible.Both))
    }

    private suspend fun data() = (repo().collectMyData() as DomainResult.Success).value

    @Test
    fun theExportIncludesTheProfilePreferencesDevicesInviteCodeAndHousehold() = runTest {
        val data = data()

        assertEquals("Ana", data.profile?.name)
        assertEquals(true, data.preferences?.enabled)
        assertEquals(listOf("tok-ana"), data.devices.map { it.token })
        assertEquals("CODE0001", data.inviteCode?.code)
        assertEquals(listOf(ana, ben), data.household.members)
    }

    @Test
    fun theExportIncludesTheTasksOfWhichThePersonIsTheOnlyResponsible() = runTest {
        assertEquals(listOf("mine"), data().tasks.map { it.id })
    }

    @Test
    fun theExportHasNothingOfThePartnerProfilePreferencesDevicesOrTasks() = runTest {
        val data = data()

        assertTrue(data.profile?.name != "Ben")
        assertEquals(false, data.preferences?.enabled == false)
        assertTrue(data.devices.none { it.token == "tok-ben" })
        assertTrue(data.tasks.none { it.id == "his" })
    }

    @Test
    fun whateverIsMissingComesOutAsNullOrEmpty() = runTest {
        users.profiles.clear()
        users.preferences.clear()
        users.devices.clear()
        users.invites.clear()

        val data = data()

        assertNull(data.profile)
        assertNull(data.preferences)
        assertNull(data.inviteCode)
        assertEquals(emptyList(), data.devices)
    }

    @Test
    fun withoutAHouseholdTheExportFailsWithNotFound() = runTest {
        householdId.current.value = null

        assertEquals(DomainResult.Failure(DomainError.NotFound), repo().collectMyData())
    }
}
