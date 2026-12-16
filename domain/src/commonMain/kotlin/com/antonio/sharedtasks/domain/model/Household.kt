package com.antonio.sharedtasks.domain.model

import kotlinx.datetime.LocalTime
import kotlin.time.Instant

/** The tasks, history and activity shared by one or two people. */
data class Household(
    val id: String,
    val members: List<PersonId>,
) {
    init {
        require(members.size in 1..2) { "A household has one or two members" }
        require(members.distinct().size == members.size) { "A person cannot be twice in a household" }
    }
}

/** The code another person types to link with its owner. */
data class InviteCode(
    val code: String,
    val expiresAt: Instant,
)

/** Settings of one person for the notices they receive. Never visible to the partner. */
data class NotificationPreferences(
    val enabled: Boolean,
    val time: LocalTime,
    val doNotDisturb: DoNotDisturb?,
    val vibration: VibrationPattern,
)

data class DoNotDisturb(val start: LocalTime, val end: LocalTime)

@kotlin.jvm.JvmInline
value class VibrationPattern(val id: String)

enum class DevicePlatform { ANDROID, IOS }

/** A phone of a person that can receive notices. */
data class Device(
    val id: String,
    val token: String,
    val platform: DevicePlatform,
    val registeredAt: Instant,
)

/** Everything stored about one person, for exporting it (FR-39). */
data class PersonalData(
    val profile: PersonProfile?,
    val preferences: NotificationPreferences?,
    val devices: List<Device>,
    val inviteCode: InviteCode?,
    val household: Household,
    val tasks: List<Task>,
)
