package com.antonio.sharedtasks.data.mapper

import com.antonio.sharedtasks.data.dto.ActivityDto
import com.antonio.sharedtasks.data.dto.DeviceDto
import com.antonio.sharedtasks.data.dto.PreferencesDto
import com.antonio.sharedtasks.data.dto.ProfileDto
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.ActivityKind
import com.antonio.sharedtasks.domain.model.Device
import com.antonio.sharedtasks.domain.model.DevicePlatform
import com.antonio.sharedtasks.domain.model.DoNotDisturb
import com.antonio.sharedtasks.domain.model.NoticeKind
import com.antonio.sharedtasks.domain.model.NoticeRecord
import com.antonio.sharedtasks.domain.model.NotificationPreferences
import com.antonio.sharedtasks.domain.model.PersonColor
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.PersonProfile
import com.antonio.sharedtasks.domain.model.VibrationPattern
import com.antonio.sharedtasks.domain.result.DomainResult
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class OtherMappersTest {

    private val ana = PersonId("ana")
    private val at = Instant.parse("2026-12-16T10:00:00Z")
    private val failure = DomainResult.Failure(DomainError.Unknown())

    private fun <T> ok(result: DomainResult<T>): T = (result as DomainResult.Success).value

    // Profile (FR-2, FR-3)

    @Test
    fun aProfileWithoutNameKeepsItAbsent() {
        val profile = PersonProfile(ana, name = null, color = PersonColor.TEAL)

        assertNull(profile.toDto().name)
        assertEquals(profile, ok(profile.toDto().toDomain("ana")))
    }

    @Test
    fun aProfileWithAnEmptyNameKeepsItEmpty() {
        val profile = PersonProfile(ana, name = "", color = PersonColor.GRAPHITE)

        assertEquals("", profile.toDto().name)
        assertEquals("", ok(profile.toDto().toDomain("ana")).name)
    }

    @Test
    fun everyColorRoundTripsAndAnUnknownOneIsRejected() {
        for (color in PersonColor.entries) {
            assertEquals(color, ok(PersonProfile(ana, "Ana", color).toDto().toDomain("ana")).color)
        }
        assertEquals(failure, ProfileDto(name = "Ana", color = "PINK").toDomain("ana"))
    }

    @Test
    fun theProfileIdComesFromTheDocumentId() {
        assertEquals(PersonId("zed"), ok(ProfileDto(name = "Z", color = "PURPLE").toDomain("zed")).id)
    }

    // Preferences (FR-31)

    @Test
    fun preferencesRoundTripWithAndWithoutDoNotDisturb() {
        val withDnd = NotificationPreferences(true, LocalTime(9, 30), DoNotDisturb(LocalTime(22, 0), LocalTime(7, 0)), VibrationPattern("short"))
        val without = withDnd.copy(enabled = false, doNotDisturb = null)

        assertEquals(withDnd, ok(withDnd.toDto().toDomain()))
        assertEquals(without, ok(without.toDto().toDomain()))
        assertEquals("09:30", withDnd.toDto().time)
    }

    @Test
    fun preferencesWithAnInvalidTimeOrHalfADoNotDisturbRangeAreRejected() {
        val valid = NotificationPreferences(true, LocalTime(9, 0), null, VibrationPattern("v")).toDto()

        assertEquals(failure, valid.copy(time = "nine").toDomain())
        assertEquals(failure, valid.copy(dndStart = "22:00", dndEnd = null).toDomain())
    }

    // Devices (FR-32)

    @Test
    fun aDeviceRoundTripsAndItsIdIsTheDocumentId() {
        val device = Device("dev-1", "token-abc", DevicePlatform.IOS, at)

        val dto = device.toDto()

        assertEquals(Timestamp.ServerTimestamp, dto.updatedAt)
        assertEquals(device, ok(dto.copy(updatedAt = at.toTimestamp()).toDomain("dev-1")))
        assertEquals(failure, DeviceDto("t", "WINDOWS_PHONE", at.toTimestamp()).toDomain("d"))
    }

    // Activity (FR-25)

    @Test
    fun anActivityLineRoundTripsForEveryKindWithAndWithoutAuthorOrDetail() {
        for (kind in ActivityKind.entries) {
            val entry = ActivityEntry("l1", kind, by = ana, at = at, detail = "x")
            assertEquals(entry, ok(entry.toDto().copy(at = at.toTimestamp()).toDomain("l1")))
        }
        val system = ActivityEntry("l2", ActivityKind.NOTICE_SENT, by = null, at = at, detail = null)
        assertEquals(system, ok(system.toDto().copy(at = at.toTimestamp()).toDomain("l2")))
        assertEquals(Timestamp.ServerTimestamp, system.toDto().at)
    }

    @Test
    fun anActivityLineOfAnUnknownKindOrWithoutTimeIsRejected() {
        assertEquals(failure, ActivityDto("PAINTED", "ana", at.toTimestamp(), null).toDomain("l"))
        assertEquals(failure, ActivityDto("DONE", "ana", null, null).toDomain("l"))
    }

    // Notices (FR-27 to FR-30)

    @Test
    fun everyNoticeKindRoundTripsThroughItsText() {
        val kinds = listOf(
            NoticeKind.Days30,
            NoticeKind.Days7,
            NoticeKind.DueDay,
            NoticeKind.Escalation(1),
            NoticeKind.Escalation(3),
            NoticeKind.PartnerReminder(LocalDate(2026, 12, 16)),
        )

        for (kind in kinds) {
            val record = NoticeRecord("t1", ana, kind, dueKey = "2027-01-10", sentAt = at)
            assertEquals(record, ok(record.toDto().copy(sentAt = at.toTimestamp()).toDomain("t1")))
        }
    }

    @Test
    fun aNoticeOfAnUnknownKindOrWithAnInvalidEscalationDayIsRejected() {
        val valid = NoticeRecord("t1", ana, NoticeKind.DueDay, "k", at).toDto().copy(sentAt = at.toTimestamp())

        assertEquals(failure, valid.copy(kind = "SMOKE_SIGNAL").toDomain("t1"))
        assertEquals(failure, valid.copy(kind = "ESCALATION_9").toDomain("t1"))
        assertEquals(failure, valid.copy(kind = "ESCALATION_x").toDomain("t1"))
        assertEquals(failure, valid.copy(kind = "PARTNER_REMINDER_nope").toDomain("t1"))
    }

    @Test
    fun theNoticeDocumentIdCombinesPersonKindAndDeadlineKey() {
        assertEquals("ana_DUE_DAY_2027-01-10", noticeDocumentId(ana, NoticeKind.DueDay, "2027-01-10"))
        assertEquals("ana_ESCALATION_2_2027-01-10", noticeDocumentId(ana, NoticeKind.Escalation(2), "2027-01-10"))
    }

    @Test
    fun aNewDeadlineKeyGivesADifferentNoticeIdSoAnEquivalentNoticeCanBeSentAgain() {
        val first = noticeDocumentId(ana, NoticeKind.Days7, "2027-01-10")
        val second = noticeDocumentId(ana, NoticeKind.Days7, "2027-02-10")

        assertEquals(false, first == second)
    }
}
