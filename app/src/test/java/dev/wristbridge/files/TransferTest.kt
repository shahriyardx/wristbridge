package dev.wristbridge.files

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferTest {
    private val data = ByteArray(50_000) { (it * 7).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    @Test
    fun `out of order chunk rejected`() {
        val t = IncomingTransfer(data.size.toLong(), ByteArrayOutputStream())
        assertFalse(t.accept(16_384, data.copyOfRange(16_384, 32_768)))
        assertEquals(0L, t.received)
    }

    @Test
    fun `resume from received offset completes and checksum matches`() {
        val sink = ByteArrayOutputStream()
        val t = IncomingTransfer(data.size.toLong(), sink)
        assertTrue(t.accept(0, data.copyOfRange(0, 16_384)))
        // Connection drops; the sender asks where to resume and continues from there.
        val resumeAt = t.received
        assertEquals(16_384L, resumeAt)
        assertTrue(t.accept(resumeAt, data.copyOfRange(16_384, data.size)))
        assertTrue(t.finish(sha))
        assertArrayEquals(data, sink.toByteArray())
    }

    @Test
    fun `wrong checksum fails`() {
        val t = IncomingTransfer(data.size.toLong(), ByteArrayOutputStream())
        t.accept(0, data)
        assertFalse(t.finish("00".repeat(32)))
    }

    @Test
    fun `short transfer fails`() {
        val t = IncomingTransfer(data.size.toLong(), ByteArrayOutputStream())
        t.accept(0, data.copyOfRange(0, 100))
        assertFalse(t.finish(sha))
    }

    @Test
    fun `chunk past declared size rejected`() {
        val t = IncomingTransfer(10, ByteArrayOutputStream())
        assertFalse(t.accept(0, ByteArray(11)))
    }

    @Test
    fun `chunk frame round trips offset and data`() {
        val payload = chunkPayload(123_456_789L, byteArrayOf(1, 2, 3))
        val (offset, bytes) = parseChunkPayload(payload)
        assertEquals(123_456_789L, offset)
        assertArrayEquals(byteArrayOf(1, 2, 3), bytes)
    }
}
