package dev.wristbridge.files

import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/** FILE_CHUNK payload: offset u64 LE, then data. */
fun chunkPayload(offset: Long, data: ByteArray): ByteArray =
    ByteBuffer.allocate(8 + data.size).order(ByteOrder.LITTLE_ENDIAN).putLong(offset).put(data).array()

fun parseChunkPayload(payload: ByteArray): Pair<Long, ByteArray> =
    ByteBuffer.wrap(payload, 0, 8).order(ByteOrder.LITTLE_ENDIAN).long to payload.copyOfRange(8, payload.size)

fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

/** Receives a file in order; a resumed sender continues from [received]. */
class IncomingTransfer(private val size: Long, private val sink: OutputStream) {
    private val digest = MessageDigest.getInstance("SHA-256")
    var received = 0L
        private set

    /** False (and nothing written) for a gap, a repeat, or data past the declared size. */
    fun accept(offset: Long, data: ByteArray): Boolean {
        if (offset != received || received + data.size > size) return false
        sink.write(data)
        digest.update(data)
        received += data.size
        return true
    }

    fun finish(sha256Hex: String): Boolean {
        sink.flush()
        return received == size && digest.digest().toHex().equals(sha256Hex, ignoreCase = true)
    }
}
