package dev.wristbridge.ui.contacts

import dev.wristbridge.pbap.CallEntry
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DescribeCallTest {
    private val now = LocalDateTime.of(2026, 12, 16, 13, 0)
    private fun call(type: String, time: LocalDateTime?) = CallEntry("Mum", "1", type, time)

    @Test
    fun `today shows clock time`() = assertEquals("Missed · 09:41", describe(call("missed", now.withHour(9).withMinute(41)), now))

    @Test
    fun `yesterday says Yesterday`() = assertEquals("Outgoing · Yesterday", describe(call("dialed", now.minusDays(1)), now))

    @Test
    fun `this week shows weekday`() = assertEquals("Incoming · Mon", describe(call("received", LocalDateTime.of(2026, 12, 14, 8, 0)), now))

    @Test
    fun `older shows date`() = assertEquals("Call · 2 Dec", describe(call("unknown", LocalDateTime.of(2026, 12, 2, 8, 0)), now))

    @Test
    fun `no time shows kind only`() = assertEquals("Missed", describe(call("missed", null), now))
}
