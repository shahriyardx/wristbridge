package dev.wristbridge.ble

import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

sealed interface GattOp {
    data class WriteChar(val uuid: UUID, val bytes: ByteArray, val withResponse: Boolean) : GattOp
    data class EnableNotify(val charUuid: UUID) : GattOp
    data class Read(val uuid: UUID) : GattOp
}

/**
 * Android GATT allows one outstanding operation; this runs them strictly in order.
 * [execute] starts an op on the stack and returns false if the stack refused it.
 */
class GattQueue(
    private val timeoutMs: Long = 5_000,
    private val execute: (GattOp) -> Boolean,
) {
    private val mutex = Mutex()
    @Volatile private var current: CompletableDeferred<Int>? = null
    @Volatile private var generation = 0

    /** Returns the GATT status of the op, or [TIMEOUT], [CLEARED], [REJECTED]. */
    suspend fun submit(op: GattOp): Int {
        val gen = generation
        return mutex.withLock {
            if (gen != generation) return@withLock CLEARED
            val done = CompletableDeferred<Int>().also { current = it }
            if (!execute(op)) return@withLock REJECTED.also { current = null }
            (withTimeoutOrNull(timeoutMs) { done.await() } ?: TIMEOUT).also { current = null }
        }
    }

    fun onComplete(status: Int) {
        current?.complete(status)
    }

    /** Fails the running op and every queued op; call on disconnect. */
    fun clear() {
        generation++
        current?.complete(CLEARED)
    }

    companion object {
        const val TIMEOUT = -1
        const val CLEARED = -2
        const val REJECTED = -3
    }
}
