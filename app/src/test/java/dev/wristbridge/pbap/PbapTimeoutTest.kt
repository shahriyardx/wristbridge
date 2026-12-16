package dev.wristbridge.pbap

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PbapTimeoutTest {
    /** Like an RFCOMM socket whose peer never answers: read blocks until the stream is closed. */
    private class SilentInput : InputStream() {
        private val closed = CountDownLatch(1)
        override fun read(): Int {
            closed.await()
            throw IOException("socket closed")
        }
        override fun close() = closed.countDown()
    }

    @Test(timeout = 10_000)
    fun `pull fails after the timeout when the iPhone never answers`() = runBlocking {
        val start = System.currentTimeMillis()
        try {
            PbapClient(timeoutMs = 300) { SilentInput() to ByteArrayOutputStream() }.pullPhonebook()
            fail("expected a timeout")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("timed out"))
        }
        assertTrue(System.currentTimeMillis() - start < 5_000)
    }
}
