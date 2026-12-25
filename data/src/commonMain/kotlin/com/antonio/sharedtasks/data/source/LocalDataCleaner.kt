package com.antonio.sharedtasks.data.source

/** Deletes everything downloaded to the phone (spec 006, FR-32). What belongs to the person is downloaded again. */
interface LocalDataCleaner {
    suspend fun clear()
}
