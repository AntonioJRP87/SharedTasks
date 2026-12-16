package com.antonio.sharedtasks.data.mapper

import com.antonio.sharedtasks.data.dto.ActivityDto
import com.antonio.sharedtasks.data.dto.DeadlineDto
import com.antonio.sharedtasks.data.dto.DeviceDto
import com.antonio.sharedtasks.data.dto.HouseholdDto
import com.antonio.sharedtasks.data.dto.InviteDto
import com.antonio.sharedtasks.data.dto.NoticeDto
import com.antonio.sharedtasks.data.dto.PreferencesDto
import com.antonio.sharedtasks.data.dto.ProfileDto
import com.antonio.sharedtasks.data.dto.TaskDto
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.ActivityKind
import com.antonio.sharedtasks.domain.model.Deadline
import com.antonio.sharedtasks.domain.model.Device
import com.antonio.sharedtasks.domain.model.DevicePlatform
import com.antonio.sharedtasks.domain.model.DoNotDisturb
import com.antonio.sharedtasks.domain.model.DoneInfo
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.InviteCode
import com.antonio.sharedtasks.domain.model.NoticeKind
import com.antonio.sharedtasks.domain.model.NoticeRecord
import com.antonio.sharedtasks.domain.model.NotificationPreferences
import com.antonio.sharedtasks.domain.model.PersonColor
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.PersonProfile
import com.antonio.sharedtasks.domain.model.Repeat
import com.antonio.sharedtasks.domain.model.Responsible
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.model.TaskStatus
import com.antonio.sharedtasks.domain.model.VibrationPattern
import com.antonio.sharedtasks.domain.result.DomainResult
import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.time.Instant

// Pure mappers between Firestore documents (DTOs) and domain entities. A document that does not make sense
// (unknown value, missing field) becomes `DomainError.Unknown` with no message: raw data is never passed on.

private const val RESPONSIBLE_BOTH = "BOTH"
private const val KIND_DAY = "DAY"
private const val KIND_INSTANT = "INSTANT"

private fun <T> invalid(): DomainResult<T> = DomainResult.Failure(DomainError.Unknown())

private inline fun <reified E : Enum<E>> parseEnum(name: String): E? = enumValues<E>().firstOrNull { it.name == name }

fun Instant.toTimestamp(): Timestamp = Timestamp(epochSeconds, nanosecondsOfSecond)

fun Timestamp.toInstant(): Instant = Instant.fromEpochSeconds(seconds, nanoseconds)

private fun BaseTimestamp?.toInstantOrNull(): Instant? = (this as? Timestamp)?.toInstant()

// Tasks

/** The document to create for this task: creation, update and done times are asked of the server. */
fun Task.toDto(): TaskDto = TaskDto(
    title = title,
    deadline = deadline.toDto(),
    responsible = when (val r = responsible) {
        is Responsible.Person -> r.id.value
        Responsible.Both -> RESPONSIBLE_BOTH
    },
    repeat = repeat.name,
    status = status.name,
    createdBy = createdBy.value,
    createdAt = Timestamp.ServerTimestamp,
    updatedAt = Timestamp.ServerTimestamp,
    doneBy = done?.by?.value,
    doneAt = if (done != null) Timestamp.ServerTimestamp else null,
    deletedAt = deletedAt?.toTimestamp(),
)

private fun Deadline.toDto(): DeadlineDto = when (this) {
    is Deadline.DayOnly -> DeadlineDto(KIND_DAY, day = date.toString(), instant = null)
    is Deadline.DayAndTime -> DeadlineDto(KIND_INSTANT, day = null, instant = instant.toTimestamp())
}

fun TaskDto.toDomain(id: String): DomainResult<Task> {
    val deadline = deadline.toDomain() ?: return invalid()
    val repeat = parseEnum<Repeat>(repeat) ?: return invalid()
    val status = parseEnum<TaskStatus>(status) ?: return invalid()
    val createdAt = createdAt.toInstantOrNull() ?: return invalid()
    val done = doneBy?.let { by -> doneAt.toInstantOrNull()?.let { DoneInfo(PersonId(by), it) } }
    return DomainResult.Success(
        Task(
            id = id,
            title = title,
            deadline = deadline,
            responsible = if (responsible == RESPONSIBLE_BOTH) Responsible.Both else Responsible.Person(PersonId(responsible)),
            repeat = repeat,
            status = status,
            createdBy = PersonId(createdBy),
            createdAt = createdAt,
            done = done,
            deletedAt = deletedAt.toInstantOrNull(),
        ),
    )
}

private fun DeadlineDto.toDomain(): Deadline? = when (kind) {
    KIND_DAY -> day?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { Deadline.DayOnly(it) }
    KIND_INSTANT -> instant?.let { Deadline.DayAndTime(it.toInstant()) }
    else -> null
}

// Profiles

fun PersonProfile.toDto(): ProfileDto = ProfileDto(name = name, color = color.name)

fun ProfileDto.toDomain(id: String): DomainResult<PersonProfile> {
    val color = parseEnum<PersonColor>(color) ?: return invalid()
    return DomainResult.Success(PersonProfile(PersonId(id), name, color))
}

// Preferences

fun NotificationPreferences.toDto(): PreferencesDto = PreferencesDto(
    enabled = enabled,
    time = time.toString(),
    dndStart = doNotDisturb?.start?.toString(),
    dndEnd = doNotDisturb?.end?.toString(),
    vibration = vibration.id,
)

fun PreferencesDto.toDomain(): DomainResult<NotificationPreferences> {
    val time = parseTime(time) ?: return invalid()
    val dnd = when {
        dndStart == null && dndEnd == null -> null
        dndStart != null && dndEnd != null -> DoNotDisturb(parseTime(dndStart) ?: return invalid(), parseTime(dndEnd) ?: return invalid())
        else -> return invalid()
    }
    return DomainResult.Success(NotificationPreferences(enabled, time, dnd, VibrationPattern(vibration)))
}

private fun parseTime(text: String): LocalTime? = runCatching { LocalTime.parse(text) }.getOrNull()

// Devices

fun Device.toDto(): DeviceDto = DeviceDto(token = token, platform = platform.name, updatedAt = Timestamp.ServerTimestamp)

fun DeviceDto.toDomain(id: String): DomainResult<Device> {
    val platform = parseEnum<DevicePlatform>(platform) ?: return invalid()
    val registeredAt = updatedAt.toInstantOrNull() ?: return invalid()
    return DomainResult.Success(Device(id, token, platform, registeredAt))
}

// Activity

fun ActivityEntry.toDto(): ActivityDto = ActivityDto(kind = kind.name, by = by?.value, at = Timestamp.ServerTimestamp, detail = detail)

fun ActivityDto.toDomain(id: String): DomainResult<ActivityEntry> {
    val kind = parseEnum<ActivityKind>(kind) ?: return invalid()
    val at = at.toInstantOrNull() ?: return invalid()
    return DomainResult.Success(ActivityEntry(id, kind, by?.let { PersonId(it) }, at, detail))
}

// Notices

fun NoticeRecord.toDto(): NoticeDto = NoticeDto(person = person.value, kind = kind.asText(), dueKey = dueKey, sentAt = Timestamp.ServerTimestamp)

fun NoticeDto.toDomain(taskId: String): DomainResult<NoticeRecord> {
    val kind = parseNoticeKind(kind) ?: return invalid()
    val sentAt = sentAt.toInstantOrNull() ?: return invalid()
    return DomainResult.Success(NoticeRecord(taskId, PersonId(person), kind, dueKey, sentAt))
}

/** The id of the notice document: one per person, kind and deadline, so a new deadline allows a new notice (FR-28). */
fun noticeDocumentId(person: PersonId, kind: NoticeKind, dueKey: String): String = "${person.value}_${kind.asText()}_$dueKey"

private const val ESCALATION_PREFIX = "ESCALATION_"
private const val PARTNER_REMINDER_PREFIX = "PARTNER_REMINDER_"

private fun NoticeKind.asText(): String = when (this) {
    NoticeKind.Days30 -> "DAYS_30"
    NoticeKind.Days7 -> "DAYS_7"
    NoticeKind.DueDay -> "DUE_DAY"
    is NoticeKind.Escalation -> "$ESCALATION_PREFIX$day"
    is NoticeKind.PartnerReminder -> "$PARTNER_REMINDER_PREFIX$localDay"
}

private fun parseNoticeKind(text: String): NoticeKind? = when {
    text == "DAYS_30" -> NoticeKind.Days30
    text == "DAYS_7" -> NoticeKind.Days7
    text == "DUE_DAY" -> NoticeKind.DueDay
    text.startsWith(ESCALATION_PREFIX) -> text.removePrefix(ESCALATION_PREFIX).toIntOrNull()
        ?.takeIf { it in 1..NoticeKind.MAX_ESCALATION_DAYS }?.let { NoticeKind.Escalation(it) }
    text.startsWith(PARTNER_REMINDER_PREFIX) -> runCatching { LocalDate.parse(text.removePrefix(PARTNER_REMINDER_PREFIX)) }
        .getOrNull()?.let { NoticeKind.PartnerReminder(it) }
    else -> null
}

// Invite codes and households (read only: the server writes them)

fun InviteDto.toDomain(): DomainResult<InviteCode> {
    val expiresAt = expiresAt.toInstantOrNull() ?: return invalid()
    return DomainResult.Success(InviteCode(code, expiresAt))
}

fun HouseholdDto.toDomain(id: String): DomainResult<Household> =
    runCatching { Household(id, members.map { PersonId(it) }) }
        .fold({ DomainResult.Success(it) }, { invalid() })
