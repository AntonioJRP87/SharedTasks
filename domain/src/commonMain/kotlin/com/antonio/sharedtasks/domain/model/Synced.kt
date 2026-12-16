package com.antonio.sharedtasks.domain.model

/** A value plus whether its last change has not reached the server yet. */
data class Synced<out T>(val value: T, val hasPendingWrites: Boolean)
