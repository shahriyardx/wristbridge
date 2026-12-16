package dev.wristbridge.pbap

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream

/** PBAP's OBEX Target UUID, 796135F0-F0C5-11D8-0966-0800200C9A66. */
val PBAP_TARGET: ByteArray = "796135F0F0C511D809660800200C9A66".chunked(2).map { it.toInt(16).toByte() }.toByteArray()

data class ObexResponse(val code: Int, val headers: Map<Int, ByteArray>)

/** The small slice of OBEX that PBAP needs: CONNECT, GET (with continue) and DISCONNECT. */
object Obex {
    const val OK = 0xA0
    const val CONTINUE = 0x90

    const val HEADER_NAME = 0x01
    const val HEADER_TYPE = 0x42
    const val HEADER_TARGET = 0x46
    const val HEADER_BODY = 0x48
    const val HEADER_END_OF_BODY = 0x49
    const val HEADER_APP_PARAMS = 0x4C
    const val HEADER_CONNECTION_ID = 0xCB

    private const val OP_CONNECT = 0x80
    private const val OP_DISCONNECT = 0x81
    private const val OP_GET_FINAL = 0x83

    fun connect(target: ByteArray): ByteArray =
        packet(OP_CONNECT, byteArrayOf(0x10, 0x00, 0xFF.toByte(), 0xFF.toByte()), bytesHeader(HEADER_TARGET, target))

    fun get(connectionId: ByteArray, name: String, type: String, appParams: ByteArray): ByteArray = packet(
        OP_GET_FINAL,
        ByteArray(0),
        byteArrayOf(HEADER_CONNECTION_ID.toByte()) + connectionId,
        unicodeHeader(HEADER_NAME, name),
        bytesHeader(HEADER_TYPE, type.toByteArray(Charsets.US_ASCII) + 0),
        bytesHeader(HEADER_APP_PARAMS, appParams),
    )

    fun getContinue(connectionId: ByteArray): ByteArray =
        packet(OP_GET_FINAL, ByteArray(0), byteArrayOf(HEADER_CONNECTION_ID.toByte()) + connectionId)

    fun disconnect(connectionId: ByteArray): ByteArray =
        packet(OP_DISCONNECT, ByteArray(0), byteArrayOf(HEADER_CONNECTION_ID.toByte()) + connectionId)

    /** Parses one response packet; a CONNECT response has 4 extra bytes before its headers. */
    fun parseResponse(b: ByteArray, isConnect: Boolean = false): ObexResponse {
        val headers = mutableMapOf<Int, ByteArray>()
        var i = if (isConnect) 7 else 3
        while (i < b.size) {
            val id = b[i].toInt() and 0xFF
            when (id shr 6) {
                0, 1 -> { // length-prefixed: unicode text or byte sequence
                    val len = u16(b, i + 1)
                    headers[id] = b.copyOfRange(i + 3, i + len)
                    i += len
                }
                2 -> { headers[id] = b.copyOfRange(i + 1, i + 2); i += 2 }
                else -> { headers[id] = b.copyOfRange(i + 1, i + 5); i += 5 }
            }
        }
        return ObexResponse(b[0].toInt() and 0xFF, headers)
    }

    fun readPacket(input: InputStream): ByteArray {
        val head = input.readFully(3)
        return head + input.readFully(u16(head, 1) - 3)
    }

    private fun InputStream.readFully(n: Int): ByteArray {
        val out = ByteArray(n)
        var read = 0
        while (read < n) {
            val r = read(out, read, n - read)
            if (r < 0) throw EOFException("OBEX stream ended")
            read += r
        }
        return out
    }

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    private fun bytesHeader(id: Int, value: ByteArray): ByteArray = byteArrayOf(id.toByte()) + u16Bytes(3 + value.size) + value

    private fun unicodeHeader(id: Int, value: String): ByteArray =
        bytesHeader(id, value.toByteArray(Charsets.UTF_16BE) + byteArrayOf(0, 0))

    private fun u16Bytes(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())

    private fun packet(opcode: Int, fixed: ByteArray, vararg headers: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val body = headers.fold(fixed) { acc, h -> acc + h }
        out.write(opcode)
        out.write(u16Bytes(3 + body.size))
        out.write(body)
        return out.toByteArray()
    }
}
