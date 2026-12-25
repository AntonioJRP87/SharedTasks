package com.antonio.sharedtasks.domain.model

import kotlin.jvm.JvmInline

/**
 * Names one attempt of a pair operation (link, unlink, delete account, new code). Whoever starts the operation makes
 * it and repeats the same one when retrying, so the server does it once and answers the same (spec 006, FR-4, FR-35).
 */
@JvmInline
value class RequestId(val value: String) {
    init {
        require(value.isNotBlank()) { "A request id cannot be empty" }
    }
}
