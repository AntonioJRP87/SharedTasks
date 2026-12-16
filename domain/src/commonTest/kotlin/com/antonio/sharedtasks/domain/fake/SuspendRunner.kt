package com.antonio.sharedtasks.domain.fake

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine

/** Runs a suspend block that never really suspends (the fakes do not), so tests need no coroutine test library. */
fun <T> runNow(block: suspend () -> T): T {
    var result: Result<T>? = null
    block.startCoroutine(Continuation(EmptyCoroutineContext) { result = it })
    return checkNotNull(result) { "The block suspended: fakes must not suspend" }.getOrThrow()
}
