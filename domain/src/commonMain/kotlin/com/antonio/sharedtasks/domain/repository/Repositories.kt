package com.antonio.sharedtasks.domain.repository

import com.antonio.sharedtasks.domain.model.ActivityEntry
import com.antonio.sharedtasks.domain.model.Device
import com.antonio.sharedtasks.domain.model.DevicePlatform
import com.antonio.sharedtasks.domain.model.Household
import com.antonio.sharedtasks.domain.model.InviteCode
import com.antonio.sharedtasks.domain.model.NoticeRecord
import com.antonio.sharedtasks.domain.model.NotificationPreferences
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.PersonProfile
import com.antonio.sharedtasks.domain.model.PersonalData
import com.antonio.sharedtasks.domain.model.RequestId
import com.antonio.sharedtasks.domain.model.Synced
import com.antonio.sharedtasks.domain.model.Task
import com.antonio.sharedtasks.domain.result.DomainResult
import com.antonio.sharedtasks.domain.task.CompletionResult
import com.antonio.sharedtasks.domain.task.TaskUpdate
import com.antonio.sharedtasks.domain.task.UndoResult
import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

/** Who is signed in. Provided by the authentication feature (KAN-43); the account id is the person's id (FR-1). */
interface CurrentUser {
    val id: PersonId
}

/** The profile of a person: their own and, for the partner, name and color only (FR-4). */
interface ProfileRepository {
    fun observeProfile(id: PersonId): Flow<Synced<PersonProfile?>>
    suspend fun saveProfile(profile: PersonProfile): DomainResult<Unit>
}

/**
 * The household of the current person and the operations that involve both people.
 * [link], [unlink] and [deleteAccount] are all-or-nothing and need a connection (FR-42 of spec 005, FR-34 of spec 006).
 *
 * Each operation takes a [RequestId]: whoever starts it makes one and repeats the same when retrying, so the server
 * does it once and answers the same (spec 006, FR-4, FR-35). A new attempt, even after a failure, uses a new one.
 *
 * Besides what each says, any of them can fail with `NoConnection`, `Unauthenticated` or `Busy` (another operation of
 * the same people is running: ask again in a moment, with the same id).
 */
interface HouseholdRepository {
    fun observeHousehold(): Flow<Household>

    /** The code of the person, made if there is none. An expired one comes back as it is until a new one is asked for. */
    suspend fun getInviteCode(): DomainResult<InviteCode>
    suspend fun regenerateInviteCode(requestId: RequestId): DomainResult<InviteCode>

    /**
     * Links with the owner of [code]. Fails with `LinkNotPossible` for every reason alike, so the owner of a code is
     * never revealed (FR-16); with `Blocked(retryAfterSeconds)` after too many failed attempts (FR-17 to FR-20), with
     * `HouseholdTooLarge` if both together would pass the limit of tasks (FR-13).
     */
    suspend fun link(code: String, requestId: RequestId): DomainResult<Household>

    /** Fails with `NoPartner` when there is nobody to unlink from (FR-23). */
    suspend fun unlink(requestId: RequestId): DomainResult<Household>

    /** Fails with `RecentLoginRequired` unless the person signed in a few minutes ago (FR-25). */
    suspend fun deleteAccount(requestId: RequestId): DomainResult<Unit>
}

/**
 * Tasks of the household. Writes only touch the fields that changed, so two people changing different
 * fields keep both changes (FR-36); each write carries the activity lines of the change.
 */
interface TaskRepository {
    fun observeTasks(): Flow<List<Synced<Task>>>
    fun observeHistory(): Flow<List<Synced<Task>>>
    fun observeTask(taskId: String): Flow<Synced<Task>?>

    suspend fun create(task: Task, activity: ActivityEntry): DomainResult<Unit>
    suspend fun update(previous: Task, update: TaskUpdate): DomainResult<Unit>
    suspend fun complete(previous: Task, result: CompletionResult): DomainResult<Unit>
    suspend fun delete(previous: Task, deleted: Task): DomainResult<Unit>
    suspend fun undo(current: Task, result: UndoResult): DomainResult<Unit>

    /** Removes for good, with their activity, the deleted tasks whose undo window has passed at [now]. */
    suspend fun purgeExpired(now: Instant): DomainResult<Unit>
}

interface ActivityRepository {
    /** The activity of a task, in chronological order (FR-26). */
    fun observeActivity(taskId: String): Flow<List<ActivityEntry>>
}

/** The notices already sent. Only the server writes them (FR-27). */
interface NoticeLogRepository {
    fun observeNotices(taskId: String): Flow<List<NoticeRecord>>
}

interface PreferencesRepository {
    fun observe(): Flow<Synced<NotificationPreferences?>>
    suspend fun save(preferences: NotificationPreferences): DomainResult<Unit>
}

interface DeviceRepository {
    suspend fun register(token: String, platform: DevicePlatform): DomainResult<Device>
    suspend fun unregister(deviceId: String): DomainResult<Unit>
}

interface ExportRepository {
    /** Everything that belongs to the current person, ready to export (the file format is another spec). */
    suspend fun collectMyData(): DomainResult<PersonalData>
}
