package com.antonio.sharedtasks.data.dto

import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.serialization.Serializable

// Shapes of the Firestore documents. Fields without a default are always written, even when null:
// the rules and queries rely on e.g. `deletedAt` being present. Times the server sets are BaseTimestamp,
// so a write can ask for the server time and a read gets the real one.

/** `kind` is "DAY" (with [day] as yyyy-MM-dd, so it never changes day with the time zone) or "INSTANT". */
@Serializable
data class DeadlineDto(
    val kind: String,
    val day: String?,
    val instant: Timestamp?,
)

@Serializable
data class TaskDto(
    val title: String,
    val deadline: DeadlineDto,
    /** The uid of the responsible person, or "BOTH". */
    val responsible: String,
    val repeat: String,
    val status: String,
    val createdBy: String,
    val createdAt: BaseTimestamp?,
    val updatedAt: BaseTimestamp?,
    val doneBy: String?,
    val doneAt: BaseTimestamp?,
    val deletedAt: BaseTimestamp?,
)

/** A missing name is kept missing (not written); an empty one is kept empty. */
@Serializable
data class ProfileDto(
    val name: String? = null,
    val color: String,
)

@Serializable
data class PreferencesDto(
    val enabled: Boolean,
    /** HH:mm */
    val time: String,
    val dndStart: String?,
    val dndEnd: String?,
    val vibration: String,
)

@Serializable
data class DeviceDto(
    val token: String,
    val platform: String,
    val updatedAt: BaseTimestamp?,
)

@Serializable
data class ActivityDto(
    val kind: String,
    val by: String?,
    val at: BaseTimestamp?,
    val detail: String?,
)

@Serializable
data class NoticeDto(
    val person: String,
    val kind: String,
    val dueKey: String,
    val sentAt: BaseTimestamp?,
)

/** Written only by the server. */
@Serializable
data class InviteDto(
    val code: String,
    val expiresAt: BaseTimestamp?,
)

/** Written only by the server: the household a person belongs to. */
@Serializable
data class MembershipDto(
    val householdId: String,
)

/** Written only by the server: who is in the household. */
@Serializable
data class HouseholdDto(
    val members: List<String>,
)
