package com.antonio.sharedtasks.data.source

import com.antonio.sharedtasks.data.dto.DeviceDto
import com.antonio.sharedtasks.data.dto.HouseholdDto
import com.antonio.sharedtasks.data.dto.InviteDto
import com.antonio.sharedtasks.data.dto.MembershipDto
import com.antonio.sharedtasks.data.dto.NoticeDto
import com.antonio.sharedtasks.data.dto.PreferencesDto
import com.antonio.sharedtasks.data.dto.ProfileDto
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.ServerTimestampBehavior
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.DeserializationStrategy

// A document that cannot be read is left out instead of breaking the whole read.
private fun <T> DocumentSnapshot.readOrNull(strategy: DeserializationStrategy<T>): SourceDoc<T>? =
    runCatching { SourceDoc(id, data(strategy, ServerTimestampBehavior.ESTIMATE), metadata.hasPendingWrites) }.getOrNull()

class FirestoreUserSource(
    private val db: () -> FirebaseFirestore = { Firebase.firestore },
) : UserSource {

    // Asked for each time: clearing the cache shuts the instance down (FirestoreLocalDataCleaner).
    private val firestore get() = db()

    override fun observeProfile(uid: String): Flow<SourceDoc<ProfileDto>?> =
        firestore.document(FirestorePaths.profile(uid)).snapshots(includeMetadataChanges = true)
            .map { if (it.exists) it.readOrNull(ProfileDto.serializer()) else null }

    override suspend fun saveProfile(uid: String, dto: ProfileDto) {
        firestore.document(FirestorePaths.profile(uid)).set(ProfileDto.serializer(), dto)
    }

    override fun observePreferences(uid: String): Flow<SourceDoc<PreferencesDto>?> =
        firestore.document(FirestorePaths.preferences(uid)).snapshots(includeMetadataChanges = true)
            .map { if (it.exists) it.readOrNull(PreferencesDto.serializer()) else null }

    override suspend fun savePreferences(uid: String, dto: PreferencesDto) {
        firestore.document(FirestorePaths.preferences(uid)).set(PreferencesDto.serializer(), dto)
    }

    override suspend fun getInvite(uid: String): InviteDto? {
        val doc = firestore.document(FirestorePaths.invite(uid)).get()
        return if (doc.exists) doc.readOrNull(InviteDto.serializer())?.data else null
    }

    override suspend fun listDevices(uid: String): List<SourceDoc<DeviceDto>> =
        firestore.collection(FirestorePaths.devices(uid)).get().documents.mapNotNull { it.readOrNull(DeviceDto.serializer()) }

    override suspend fun saveDevice(uid: String, deviceId: String, dto: DeviceDto) {
        firestore.document(FirestorePaths.device(uid, deviceId)).set(DeviceDto.serializer(), dto)
    }

    override suspend fun removeDevice(uid: String, deviceId: String) {
        firestore.document(FirestorePaths.device(uid, deviceId)).delete()
    }
}

class FirestoreNoticeSource(
    private val db: () -> FirebaseFirestore = { Firebase.firestore },
) : NoticeSource {

    // Asked for each time: clearing the cache shuts the instance down (FirestoreLocalDataCleaner).
    private val firestore get() = db()
    override fun observeNotices(householdId: String, taskId: String): Flow<List<SourceDoc<NoticeDto>>> =
        firestore.collection(FirestorePaths.notices(householdId, taskId)).snapshots(includeMetadataChanges = true)
            .map { snapshot -> snapshot.documents.mapNotNull { it.readOrNull(NoticeDto.serializer()) } }
}

class FirestoreHouseholdSource(
    private val db: () -> FirebaseFirestore = { Firebase.firestore },
) : HouseholdSource {

    // Asked for each time: clearing the cache shuts the instance down (FirestoreLocalDataCleaner).
    private val firestore get() = db()
    override suspend fun getHousehold(householdId: String): HouseholdDto? {
        val doc = firestore.document(FirestorePaths.household(householdId)).get()
        return if (doc.exists) doc.readOrNull(HouseholdDto.serializer())?.data else null
    }

    override fun observeHousehold(householdId: String): Flow<HouseholdDto?> =
        firestore.document(FirestorePaths.household(householdId)).snapshots
            .map { if (it.exists) it.readOrNull(HouseholdDto.serializer())?.data else null }

    // Metadata changes too: when the connection comes back, the server confirming that there is no pointer is an event.
    override fun observeHouseholdId(uid: String): Flow<String?> =
        firestore.document(FirestorePaths.membership(uid)).snapshots(includeMetadataChanges = true)
            .map { if (it.exists) it.readOrNull(MembershipDto.serializer())?.data?.householdId else null }
}
