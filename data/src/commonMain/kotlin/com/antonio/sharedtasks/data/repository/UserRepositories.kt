package com.antonio.sharedtasks.data.repository

import com.antonio.sharedtasks.data.error.toDomainError
import com.antonio.sharedtasks.data.mapper.toDomain
import com.antonio.sharedtasks.data.mapper.toDto
import com.antonio.sharedtasks.data.source.HouseholdIdProvider
import com.antonio.sharedtasks.data.source.NoticeSource
import com.antonio.sharedtasks.data.source.UserSource
import com.antonio.sharedtasks.domain.error.DomainError
import com.antonio.sharedtasks.domain.model.Device
import com.antonio.sharedtasks.domain.model.DevicePlatform
import com.antonio.sharedtasks.domain.model.NoticeRecord
import com.antonio.sharedtasks.domain.model.NotificationPreferences
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.model.PersonProfile
import com.antonio.sharedtasks.domain.model.Synced
import com.antonio.sharedtasks.domain.repository.CurrentUser
import com.antonio.sharedtasks.domain.repository.DeviceRepository
import com.antonio.sharedtasks.domain.repository.NoticeLogRepository
import com.antonio.sharedtasks.domain.repository.PreferencesRepository
import com.antonio.sharedtasks.domain.repository.ProfileRepository
import com.antonio.sharedtasks.domain.result.DomainResult
import com.antonio.sharedtasks.domain.task.TaskValidator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private suspend fun <T> guarded(block: suspend () -> DomainResult<T>): DomainResult<T> =
    try {
        block()
    } catch (e: Throwable) {
        DomainResult.Failure(e.toDomainError())
    }

/** Profiles: anyone in the household can read name and color; only the owner writes (FR-2, FR-4). */
class ProfileRepositoryImpl(
    private val users: UserSource,
    private val currentUser: CurrentUser,
) : ProfileRepository {

    override fun observeProfile(id: PersonId): Flow<Synced<PersonProfile?>> =
        users.observeProfile(id.value).map { doc ->
            val profile = doc?.let { (it.data.toDomain(it.id) as? DomainResult.Success)?.value }
            Synced(profile, doc?.hasPendingWrites ?: false)
        }

    override suspend fun saveProfile(profile: PersonProfile): DomainResult<Unit> {
        if (profile.id != currentUser.id) return DomainResult.Failure(DomainError.PermissionDenied)
        val check = TaskValidator.validateName(profile.name)
        if (check is DomainResult.Failure) return check
        return guarded {
            users.saveProfile(profile.id.value, profile.toDto())
            DomainResult.Success(Unit)
        }
    }
}

/** Notification preferences of the current person only: the partner never reads them (FR-4, FR-31). */
class PreferencesRepositoryImpl(
    private val users: UserSource,
    private val currentUser: CurrentUser,
) : PreferencesRepository {

    override fun observe(): Flow<Synced<NotificationPreferences?>> =
        users.observePreferences(currentUser.id.value).map { doc ->
            val prefs = doc?.let { (it.data.toDomain() as? DomainResult.Success)?.value }
            Synced(prefs, doc?.hasPendingWrites ?: false)
        }

    override suspend fun save(preferences: NotificationPreferences): DomainResult<Unit> = guarded {
        users.savePreferences(currentUser.id.value, preferences.toDto())
        DomainResult.Success(Unit)
    }
}

/** The phones of the current person that can receive notices; several are allowed (FR-32). */
@OptIn(ExperimentalUuidApi::class)
class DeviceRepositoryImpl(
    private val users: UserSource,
    private val currentUser: CurrentUser,
    private val newId: () -> String = { Uuid.random().toString() },
    private val now: () -> Instant = { Clock.System.now() },
) : DeviceRepository {

    override suspend fun register(token: String, platform: DevicePlatform): DomainResult<Device> = guarded {
        val uid = currentUser.id.value
        // The same token registered again refreshes its device instead of adding another one.
        val existing = users.listDevices(uid).firstOrNull { it.data.token == token }
        val device = Device(existing?.id ?: newId(), token, platform, now())
        users.saveDevice(uid, device.id, device.toDto())
        DomainResult.Success(device)
    }

    override suspend fun unregister(deviceId: String): DomainResult<Unit> = guarded {
        users.removeDevice(currentUser.id.value, deviceId)
        DomainResult.Success(Unit)
    }
}

/** Read only: the server writes the notices (KAN-61). */
class NoticeLogRepositoryImpl(
    private val notices: NoticeSource,
    private val households: HouseholdIdProvider,
) : NoticeLogRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeNotices(taskId: String): Flow<List<NoticeRecord>> =
        households.observeHouseholdId().flatMapLatest { householdId ->
            if (householdId == null) {
                flowOf(emptyList())
            } else {
                notices.observeNotices(householdId, taskId).map { docs ->
                    docs.mapNotNull { (it.data.toDomain(taskId) as? DomainResult.Success)?.value }
                }
            }
        }
}
