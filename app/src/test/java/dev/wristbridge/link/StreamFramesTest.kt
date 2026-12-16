package dev.wristbridge.link

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamFramesTest {
    @Test
    fun `readFrame reads frames written back to back`() {
        val out = ByteArrayOutputStream()
        writeFrame(out, Frame(FrameType.FILE_CHUNK, ByteArray(20_000) { it.toByte() }))
        writeFrame(out, Frame(FrameType.FILE_END, "{}".toByteArray()))
        val input = ByteArrayInputStream(out.toByteArray())
        val first = readFrame(input)
        assertEquals(FrameType.FILE_CHUNK, first.type)
        assertEquals(20_000, first.payload.size)
        assertArrayEquals("{}".toByteArray(), readFrame(input).payload)
    }

    @Test(expected = EOFException::class)
    fun `readFrame throws at end of stream`() {
        readFrame(ByteArrayInputStream(ByteArray(0)))
    }

    @Test(expected = java.io.IOException::class)
    fun `readFrame rejects absurd lengths`() {
        readFrame(ByteArrayInputStream(byteArrayOf(0x26, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x7F)))
    }
}
