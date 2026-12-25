package com.antonio.sharedtasks.data.source

/**
 * Where each document lives. What the partner may read is decided by these places and the security rules:
 * the profile is the user document itself; preferences, invite code and devices are in sub-collections
 * only their owner can read (FR-4).
 */
object FirestorePaths {
    fun profile(uid: String) = "users/$uid"
    fun privateFolder(uid: String) = "users/$uid/private"
    fun preferences(uid: String) = "${privateFolder(uid)}/preferences"
    fun invite(uid: String) = "${privateFolder(uid)}/invite"
    fun devices(uid: String) = "users/$uid/devices"
    fun device(uid: String, deviceId: String) = "${devices(uid)}/$deviceId"
    fun membership(uid: String) = "memberships/$uid"

    fun household(householdId: String) = "households/$householdId"
    fun taskCount(householdId: String) = "${household(householdId)}/meta/count"
    fun tasks(householdId: String) = "${household(householdId)}/tasks"
    fun task(householdId: String, taskId: String) = "${tasks(householdId)}/$taskId"
    fun activity(householdId: String, taskId: String) = "${task(householdId, taskId)}/activity"
    fun notices(householdId: String, taskId: String) = "${task(householdId, taskId)}/notices"
}
