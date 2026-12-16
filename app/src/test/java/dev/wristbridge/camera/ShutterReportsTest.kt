package dev.wristbridge.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShutterReportsTest {
    @Test
    fun `press sets the volume up bit and release clears it`() {
        assertArrayEquals(byteArrayOf(0x01), ShutterReports.PRESS)
        assertArrayEquals(byteArrayOf(0x00), ShutterReports.RELEASE)
    }

    @Test
    fun `descriptor is a consumer control with volume increment only`() {
        val d = ShutterReports.DESCRIPTOR.map { it.toInt() and 0xFF }
        assertEquals(listOf(0x05, 0x0C, 0x09, 0x01), d.take(4)) // Usage Page Consumer, Usage Consumer Control
        assertTrue(d.windowed(2).contains(listOf(0x09, 0xE9))) // Usage Volume Increment
        assertTrue(d.windowed(2).contains(listOf(0x85, ShutterReports.REPORT_ID)))
        assertEquals(0xC0, d.last()) // End Collection
    }
}
