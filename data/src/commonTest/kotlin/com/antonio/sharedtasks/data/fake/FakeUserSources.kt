package com.antonio.sharedtasks.data.fake

import com.antonio.sharedtasks.data.dto.DeviceDto
import com.antonio.sharedtasks.data.dto.HouseholdDto
import com.antonio.sharedtasks.data.dto.InviteDto
import com.antonio.sharedtasks.data.dto.NoticeDto
import com.antonio.sharedtasks.data.dto.PreferencesDto
import com.antonio.sharedtasks.data.dto.ProfileDto
import com.antonio.sharedtasks.data.source.Connectivity
import com.antonio.sharedtasks.data.source.HouseholdSource
import com.antonio.sharedtasks.data.source.NoticeSource
import com.antonio.sharedtasks.data.source.SourceDoc
import com.antonio.sharedtasks.data.source.UserSource
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.repository.CurrentUser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeCurrentUser(override val id: PersonId) : CurrentUser

/** Everything stored per person, keyed by uid, like the `users` collection. */
class FakeUserSource : UserSource {
    val profiles = mutableMapOf<String, ProfileDto>()
    val preferences = mutableMapOf<String, PreferencesDto>()
    val invites = mutableMapOf<String, InviteDto>()
    val devices = mutableMapOf<String, MutableMap<String, DeviceDto>>()
    val writes = mutableListOf<String>()
    var pending = false
    var failWith: Throwable? = null
    private val changes = MutableStateFlow(0)

    private fun check() {
        failWith?.let { throw it }
    }

    override fun observeProfile(uid: String): Flow<SourceDoc<ProfileDto>?> = changes.map { profiles[uid]?.let { SourceDoc(uid, it, pending) } }

    override suspend fun saveProfile(uid: String, dto: ProfileDto) {
        check()
        writes += "profile:$uid"
        profiles[uid] = dto
        changes.value++
    }

    override fun observePreferences(uid: String): Flow<SourceDoc<PreferencesDto>?> =
        changes.map { preferences[uid]?.let { SourceDoc("preferences", it, pending) } }

    override suspend fun savePreferences(uid: String, dto: PreferencesDto) {
        check()
        writes += "preferences:$uid"
        preferences[uid] = dto
        changes.value++
    }

    override suspend fun getInvite(uid: String): InviteDto? {
        check()
        return invites[uid]
    }

    override suspend fun listDevices(uid: String): List<SourceDoc<DeviceDto>> {
        check()
        return devices[uid].orEmpty().map { (id, dto) -> SourceDoc(id, dto, false) }
    }

    override suspend fun saveDevice(uid: String, deviceId: String, dto: DeviceDto) {
        check()
        writes += "device:$uid:$deviceId"
        devices.getOrPut(uid) { mutableMapOf() }[deviceId] = dto
    }

    override suspend fun removeDevice(uid: String, deviceId: String) {
        check()
        writes += "remove:$uid:$deviceId"
        devices[uid]?.remove(deviceId)
    }
}

class FakeNoticeSource : NoticeSource {
    private val notices = mutableMapOf<String, List<NoticeDto>>()
    private val changes = MutableStateFlow(0)

    fun seed(householdId: String, taskId: String, vararg dtos: NoticeDto) {
        notices["$householdId/$taskId"] = dtos.toList()
        changes.value++
    }

    override fun observeNotices(householdId: String, taskId: String): Flow<List<SourceDoc<NoticeDto>>> =
        changes.map { notices["$householdId/$taskId"].orEmpty().mapIndexed { i, dto -> SourceDoc("n$i", dto, false) } }
}

class FakeHouseholdSource : HouseholdSource {
    val households = mutableMapOf<String, HouseholdDto>()

    /** The pointer of each person, like the `memberships` collection. */
    val memberships = MutableStateFlow(emptyMap<String, String>())

    /** Households whose listener is refused, as the old one is after the pointer moves. */
    val refused = mutableSetOf<String>()

    private val changes = MutableStateFlow(0)

    fun put(householdId: String, vararg members: String) {
        households[householdId] = HouseholdDto(members.toList())
        changes.value++
    }

    fun point(uid: String, householdId: String?) {
        memberships.value = if (householdId == null) memberships.value - uid else memberships.value + (uid to householdId)
    }

    override suspend fun getHousehold(householdId: String): HouseholdDto? = households[householdId]

    override fun observeHousehold(householdId: String): Flow<HouseholdDto?> = changes.map {
        check(householdId !in refused) { "permission denied" }
        households[householdId]
    }

    override fun observeHouseholdId(uid: String): Flow<String?> = memberships.map { it[uid] }
}

class FakeConnectivity(var online: Boolean = true) : Connectivity {
    override suspend fun isOnline(): Boolean = online
}
