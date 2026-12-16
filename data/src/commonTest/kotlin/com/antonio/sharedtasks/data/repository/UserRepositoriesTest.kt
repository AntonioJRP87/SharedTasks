package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.dto.NoticeDto
import com.antonio.sharedtasks.data.dto.PreferencesDto
import com.antonio.sharedtasks.data.fake.FakeCurrentUser
import com.antonio.sharedtasks.data.fake.FakeHouseholdIdProvider
import com.antonio.sharedtasks.data.fake.FakeNoticeSource
import com.antonio.sharedtasks.data.fake.FakeUserSource
import com.antonio.sharedtasks.data.fake.runTest
import com.antonio.sharedtasks.data.mapper.toTimestamp
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.DevicePlatform
import com.antonio.sharedtasks.domain.model.DoNotDisturb
import com.antonio.sharedtasks.domain.model.NoticeKind
import com.antonio.sharedtasks.domain.model.NotificationPreferences
import com.antonio.sharedtasks.domain.model.PersonColor
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.PersonProfile
import com.antonio.sharedtasks.domain.model.VibrationPattern
import com.antonio.sharedtasks.domain.result.DomainResult
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class UserRepositoriesTest {

    private val ana = PersonId("ana")
    private val ben = PersonId("ben")
    private val at = Instant.parse("2026-12-16T10:00:00Z")

    private val users = FakeUserSource()
    private val me = FakeCurrentUser(ana)

    private fun <T> ok(result: DomainResult<T>): T = (result as DomainResult.Success).value

    // Profile (FR-2, FR-3, FR-4, FR-5)

    @Test
    fun aSavedProfileIsReadBack() = runTest {
        val repo = ProfileRepositoryImpl(users, me)
        val profile = PersonProfile(ana, "Ana", PersonColor.TERRACOTTA)

        ok(repo.saveProfile(profile))

        assertEquals(profile, repo.observeProfile(ana).first().value)
    }

    @Test
    fun aProfileWithoutNameOrWithAnEmptyNameIsKeptAsItIs() = runTest {
        val repo = ProfileRepositoryImpl(users, me)

        ok(repo.saveProfile(PersonProfile(ana, null, PersonColor.TEAL)))
        assertNull(repo.observeProfile(ana).first().value?.name)

        ok(repo.saveProfile(PersonProfile(ana, "", PersonColor.TEAL)))
        assertEquals("", repo.observeProfile(ana).first().value?.name)
    }

    @Test
    fun theProfileOfThePartnerCanBeReadButNotWritten() = runTest {
        users.profiles["ben"] = com.antonio.sharedtasks.data.dto.ProfileDto("Ben", "PURPLE")
        val repo = ProfileRepositoryImpl(users, me)

        assertEquals("Ben", repo.observeProfile(ben).first().value?.name)
        assertEquals(
            DomainResult.Failure(DomainError.PermissionDenied),
            repo.saveProfile(PersonProfile(ben, "Hacked", PersonColor.GRAPHITE)),
        )
        assertEquals("Ben", users.profiles["ben"]?.name)
    }

    @Test
    fun aNameLongerThanFortyCharactersIsRejectedAndNothingIsWritten() = runTest {
        val repo = ProfileRepositoryImpl(users, me)

        assertEquals(DomainResult.Failure(DomainError.NameTooLong), repo.saveProfile(PersonProfile(ana, "n".repeat(41), PersonColor.PURPLE)))
        assertTrue(users.writes.isEmpty())
    }

    @Test
    fun aMissingProfileIsNullAndThePendingFlagIsCarried() = runTest {
        val repo = ProfileRepositoryImpl(users, me)
        assertNull(repo.observeProfile(ana).first().value)

        users.profiles["ana"] = com.antonio.sharedtasks.data.dto.ProfileDto("Ana", "TEAL")
        users.pending = true
        assertEquals(true, repo.observeProfile(ana).first().hasPendingWrites)
    }

    // Preferences (FR-31)

    @Test
    fun savedPreferencesAreReadBackFromTheOwnDocument() = runTest {
        val repo = PreferencesRepositoryImpl(users, me)
        val prefs = NotificationPreferences(true, LocalTime(9, 0), DoNotDisturb(LocalTime(22, 0), LocalTime(7, 0)), VibrationPattern("short"))

        ok(repo.save(prefs))

        assertEquals(prefs, repo.observe().first().value)
        assertEquals(listOf("preferences:ana"), users.writes)
        assertTrue(users.preferences.keys == setOf("ana"))
    }

    @Test
    fun withoutSavedPreferencesTheValueIsNull() = runTest {
        assertNull(PreferencesRepositoryImpl(users, me).observe().first().value)
    }

    @Test
    fun storedPreferencesThatDoNotMakeSenseAreTreatedAsMissing() = runTest {
        users.preferences["ana"] = PreferencesDto(true, "nine", null, null, "v")

        assertNull(PreferencesRepositoryImpl(users, me).observe().first().value)
    }

    // Devices (FR-32)

    @Test
    fun registeringADeviceStoresItUnderTheOwnPersonOnly() = runTest {
        val repo = DeviceRepositoryImpl(users, me, newId = { "d1" }, now = { at })

        val device = ok(repo.register("token-1", DevicePlatform.ANDROID))

        assertEquals("d1", device.id)
        assertEquals("token-1", device.token)
        assertEquals(setOf("ana"), users.devices.keys)
        assertEquals("token-1", users.devices.getValue("ana").getValue("d1").token)
    }

    @Test
    fun aPersonCanHaveSeveralDevices() = runTest {
        var next = 0
        val repo = DeviceRepositoryImpl(users, me, newId = { "d${++next}" }, now = { at })

        ok(repo.register("token-1", DevicePlatform.ANDROID))
        ok(repo.register("token-2", DevicePlatform.IOS))

        assertEquals(setOf("d1", "d2"), users.devices.getValue("ana").keys)
    }

    @Test
    fun registeringTheSameTokenAgainDoesNotCreateAnotherDevice() = runTest {
        var next = 0
        val repo = DeviceRepositoryImpl(users, me, newId = { "d${++next}" }, now = { at })

        val first = ok(repo.register("token-1", DevicePlatform.ANDROID))
        val again = ok(repo.register("token-1", DevicePlatform.ANDROID))

        assertEquals(first.id, again.id)
        assertEquals(1, users.devices.getValue("ana").size)
    }

    @Test
    fun unregisteringADeviceRemovesOnlyThatOne() = runTest {
        var next = 0
        val repo = DeviceRepositoryImpl(users, me, newId = { "d${++next}" }, now = { at })
        ok(repo.register("token-1", DevicePlatform.ANDROID))
        ok(repo.register("token-2", DevicePlatform.IOS))

        ok(repo.unregister("d1"))

        assertEquals(setOf("d2"), users.devices.getValue("ana").keys)
    }

    @Test
    fun aFailureWhileRegisteringBecomesADomainError() = runTest {
        users.failWith = FirebaseFirestoreException("down", FirestoreExceptionCode.UNAVAILABLE)

        val result = DeviceRepositoryImpl(users, me, newId = { "d1" }, now = { at }).register("t", DevicePlatform.IOS)

        assertEquals(DomainResult.Failure(DomainError.NoConnection), result)
    }

    // Notices (FR-27)

    @Test
    fun theNoticesOfATaskAreReadOnlyForTheHouseholdAndInvalidOnesAreLeftOut() = runTest {
        val source = FakeNoticeSource()
        val valid = NoticeDto("ana", "DUE_DAY", "2027-01-10", at.toTimestamp())
        source.seed("h1", "t1", valid, valid.copy(kind = "SMOKE_SIGNAL"))
        val repo = NoticeLogRepositoryImpl(source, FakeHouseholdIdProvider("h1"))

        val records = repo.observeNotices("t1").first()

        assertEquals(1, records.size)
        assertEquals(NoticeKind.DueDay, records.single().kind)
        assertEquals("t1", records.single().taskId)
    }

    @Test
    fun withoutAHouseholdThereAreNoNotices() = runTest {
        assertEquals(emptyList(), NoticeLogRepositoryImpl(FakeNoticeSource(), FakeHouseholdIdProvider(null)).observeNotices("t1").first())
    }

    @Test
    fun partnerRemindersCanBeReadBackWithTheirDay() = runTest {
        val source = FakeNoticeSource()
        source.seed("h1", "t1", NoticeDto("ben", "PARTNER_REMINDER_2026-12-16", "k", at.toTimestamp()))

        val kind = NoticeLogRepositoryImpl(source, FakeHouseholdIdProvider("h1")).observeNotices("t1").first().single().kind

        assertEquals(NoticeKind.PartnerReminder(LocalDate(2026, 12, 16)), kind)
    }

}
