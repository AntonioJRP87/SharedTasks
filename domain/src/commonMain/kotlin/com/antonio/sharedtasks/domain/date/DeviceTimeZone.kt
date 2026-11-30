package com.antonio.sharedtasks.domain.date

import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone

/**
 * The time zone of the device, or UTC when the device cannot tell it.
 *
 * The zone is read again on every call and never stored, so a change of zone (for instance while
 * travelling) shows up the next time it is asked for. Callers should read it once per operation.
 *
 * Only [IllegalTimeZoneException] falls back to UTC; any other failure is not hidden.
 *
 * @param read where the zone comes from; it is a parameter so that tests can control it.
 */
fun deviceTimeZoneOrUtc(read: () -> TimeZone = { TimeZone.currentSystemDefault() }): TimeZone =
    try {
        read()
    } catch (e: IllegalTimeZoneException) {
        TimeZone.UTC
    }
