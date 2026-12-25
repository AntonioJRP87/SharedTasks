package com.antonio.sharedtasks.data.source

import com.antonio.sharedtasks.data.dto.DeviceDto
import com.antonio.sharedtasks.data.dto.HouseholdDto
import com.antonio.sharedtasks.data.dto.InviteDto
import com.antonio.sharedtasks.data.dto.NoticeDto
import com.antonio.sharedtasks.data.dto.PreferencesDto
import com.antonio.sharedtasks.data.dto.ProfileDto
import kotlinx.coroutines.flow.Flow

/** What is stored per person (`users/{uid}` and below). */
interface UserSource {
    fun observeProfile(uid: String): Flow<SourceDoc<ProfileDto>?>
    suspend fun saveProfile(uid: String, dto: ProfileDto)
    fun observePreferences(uid: String): Flow<SourceDoc<PreferencesDto>?>
    suspend fun savePreferences(uid: String, dto: PreferencesDto)
    suspend fun getInvite(uid: String): InviteDto?
    suspend fun listDevices(uid: String): List<SourceDoc<DeviceDto>>
    suspend fun saveDevice(uid: String, deviceId: String, dto: DeviceDto)
    suspend fun removeDevice(uid: String, deviceId: String)
}

/** The record of notices sent for a task. Only the server writes it. */
interface NoticeSource {
    fun observeNotices(householdId: String, taskId: String): Flow<List<SourceDoc<NoticeDto>>>
}

/** The household document. Only the server writes it. */
interface HouseholdSource {
    suspend fun getHousehold(householdId: String): HouseholdDto?

    fun observeHousehold(householdId: String): Flow<HouseholdDto?>

    /** The household the person points to (`memberships/{uid}`), or null while they have none. */
    fun observeHouseholdId(uid: String): Flow<String?>
}

/** Whether the server can be reached right now (FR-34). */
interface Connectivity {
    suspend fun isOnline(): Boolean
}
