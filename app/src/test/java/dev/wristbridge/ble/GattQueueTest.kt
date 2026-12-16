package dev.wristbridge.ble

import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class GattQueueTest {
    private val a = GattOp.Read(UUID.randomUUID())
    private val b = GattOp.Read(UUID.randomUUID())

    @Test
    fun `ops run strictly one at a time`() = runTest {
        val started = mutableListOf<GattOp>()
        val queue = GattQueue(timeoutMs = 5_000) { started += it; true }

        val first = async { queue.submit(a) }
        val second = async { queue.submit(b) }
        runCurrent()
        assertEquals(listOf<GattOp>(a), started)

        queue.onComplete(0)
        runCurrent()
        assertEquals(listOf(a, b), started)
        queue.onComplete(0)

        assertEquals(0, first.await())
        assertEquals(0, second.await())
    }

    @Test
    fun `timeout advances queue`() = runTest {
        val started = mutableListOf<GattOp>()
        val queue = GattQueue(timeoutMs = 5_000) { started += it; true }

        val first = async { queue.submit(a) }
        val second = async { queue.submit(b) }
        advanceTimeBy(5_001)
        runCurrent()

        assertEquals(GattQueue.TIMEOUT, first.await())
        assertEquals(listOf(a, b), started)
        queue.onComplete(0)
        assertEquals(0, second.await())
    }

    @Test
    fun `clear on disconnect drops pending ops`() = runTest {
        val started = mutableListOf<GattOp>()
        val queue = GattQueue(timeoutMs = 5_000) { started += it; true }

        val first = async { queue.submit(a) }
        val second = async { queue.submit(b) }
        runCurrent()
        queue.clear()
        runCurrent()

        assertEquals(GattQueue.CLEARED, first.await())
        assertEquals(GattQueue.CLEARED, second.await())
        assertEquals(listOf<GattOp>(a), started)
    }

    @Test
    fun `op the stack refuses fails immediately`() = runTest {
        val queue = GattQueue(timeoutMs = 5_000) { false }
        assertEquals(GattQueue.REJECTED, queue.submit(a))
    }
}
