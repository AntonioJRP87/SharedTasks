package com.antonio.sharedtasks.data.fake

import com.antonio.sharedtasks.data.source.LocalDataCleaner

class FakeLocalDataCleaner(private val onClear: () -> Unit = {}) : LocalDataCleaner {
    var clears = 0

    override suspend fun clear() {
        clears++
        onClear()
    }
}
