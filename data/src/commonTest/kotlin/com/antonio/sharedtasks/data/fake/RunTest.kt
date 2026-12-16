package com.antonio.sharedtasks.data.fake

/** Runs a suspending test body to completion (no coroutine test library is available). */
expect fun <T> runTest(block: suspend () -> T): T
