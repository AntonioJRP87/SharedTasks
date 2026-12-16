package com.antonio.sharedtasks.data.fake

import kotlinx.coroutines.runBlocking

actual fun <T> runTest(block: suspend () -> T): T = runBlocking { block() }
