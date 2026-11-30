package com.antonio.sharedtasks.domain.date

import com.antonio.sharedtasks.domain.model.Deadline
import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class DeviceTimeZoneTest {

    private val madrid = TimeZone.of("Europe/Madrid")
    private val canary = TimeZone.of("Atlantic/Canary")

    @Test
    fun returnsTheZoneTheDeviceReports() {
        assertEquals(madrid, deviceTimeZoneOrUtc { madrid })
    }

    @Test
    fun fallsBackToUtcWhenTheDeviceZoneIsNotAvailable() {
        val zone = deviceTimeZoneOrUtc { throw IllegalTimeZoneException("unknown zone") }

        assertEquals(TimeZone.UTC, zone)
    }

    @Test
    fun anyOtherFailureIsNotHidden() {
        assertFailsWith<IllegalStateException> {
            deviceTimeZoneOrUtc { throw IllegalStateException("something else broke") }
        }
    }

    @Test
    fun theZoneIsReadAgainOnEveryCall() {
        val zones = ArrayDeque(listOf(madrid, canary))
        val read = { zones.removeFirst() }

        assertEquals(madrid, deviceTimeZoneOrUtc(read))
        assertEquals(canary, deviceTimeZoneOrUtc(read))
    }

    @Test
    fun resultsFollowTheZoneOfEachCall() {
        val deadline = Deadline.DayAndTime(Instant.parse("2026-11-30T23:30:00Z"))
        val now = Instant.parse("2026-06-15T10:00:00Z")
        val zones = ArrayDeque(listOf(madrid, canary))
        val read = { zones.removeFirst() }

        assertEquals("1 dic, 00:30", deadline.formatShort(now, deviceTimeZoneOrUtc(read)))
        assertEquals("30 nov, 23:30", deadline.formatShort(now, deviceTimeZoneOrUtc(read)))
    }

    // The only test that reads the real device: it checks the default reader is wired to the system zone.
    // On a device whose zone is UTC it cannot tell the two apart.
    @Test
    fun byDefaultItReadsTheRealSystemZone() {
        assertEquals(TimeZone.currentSystemDefault(), deviceTimeZoneOrUtc())
    }
}
