package com.antonio.sharedtasks.data.source

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FirestorePathsTest {

    @Test
    fun theProfileIsTheUserDocumentItselfSoThePartnerCanReadIt() {
        assertEquals("users/ana", FirestorePaths.profile("ana"))
    }

    @Test
    fun preferencesAndTheInviteCodeLiveUnderThePrivateFolderOfThePerson() {
        assertEquals("users/ana/private/preferences", FirestorePaths.preferences("ana"))
        assertEquals("users/ana/private/invite", FirestorePaths.invite("ana"))
        assertTrue(FirestorePaths.preferences("ana").startsWith(FirestorePaths.privateFolder("ana") + "/"))
    }

    @Test
    fun devicesLiveUnderTheirOwnFolderOfThePersonAndNotUnderTheProfile() {
        assertEquals("users/ana/devices", FirestorePaths.devices("ana"))
        assertEquals("users/ana/devices/d1", FirestorePaths.device("ana", "d1"))
    }

    @Test
    fun noPrivatePathIsTheProfilePathNorInsideAnotherPersonsFolder() {
        val private = listOf(FirestorePaths.preferences("ana"), FirestorePaths.invite("ana"), FirestorePaths.device("ana", "d"))

        assertTrue(private.none { it == FirestorePaths.profile("ana") })
        assertTrue(private.none { it.startsWith("users/ben/") })
    }

    @Test
    fun tasksAndTheirActivityAndNoticesLiveUnderTheHousehold() {
        assertEquals("households/h1", FirestorePaths.household("h1"))
        assertEquals("households/h1/tasks", FirestorePaths.tasks("h1"))
        assertEquals("households/h1/tasks/t1", FirestorePaths.task("h1", "t1"))
        assertEquals("households/h1/tasks/t1/activity", FirestorePaths.activity("h1", "t1"))
        assertEquals("households/h1/tasks/t1/notices", FirestorePaths.notices("h1", "t1"))
    }

    @Test
    fun theMembershipOfAPersonIsItsOwnDocument() {
        assertEquals("memberships/ana", FirestorePaths.membership("ana"))
    }
}
