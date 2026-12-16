package dev.wristbridge.pbap

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ObexTest {
    private fun hex(s: String) = s.split(" ").filter { it.isNotEmpty() }.map { it.toInt(16).toByte() }.toByteArray()

    private val pbapTarget = "79 61 35 F0 F0 C5 11 D8 09 66 08 00 20 0C 9A 66"

    @Test
    fun `connect encodes version flags max packet and PBAP target`() {
        assertArrayEquals(hex("80 00 1A 10 00 FF FF 46 00 13 $pbapTarget"), Obex.connect(PBAP_TARGET))
    }

    @Test
    fun `parseResponse splits headers`() {
        val r = Obex.parseResponse(hex("A0 00 0F CB 00 00 00 07 48 00 06 68 69 21"))
        assertEquals(0xA0, r.code)
        assertArrayEquals(hex("00 00 00 07"), r.headers[0xCB])
        assertArrayEquals("hi!".toByteArray(), r.headers[0x48])
    }

    private fun response(code: Int, vararg headers: ByteArray): ByteArray {
        val body = headers.fold(ByteArray(0)) { acc, h -> acc + h }
        val len = 3 + body.size
        return byteArrayOf(code.toByte(), (len shr 8).toByte(), len.toByte()) + body
    }

    private fun bytesHeader(id: Int, value: ByteArray): ByteArray {
        val len = 3 + value.size
        return byteArrayOf(id.toByte(), (len shr 8).toByte(), len.toByte()) + value
    }

    @Test
    fun `PbapClient assembles multi-packet GET`() = runTest {
        val connectionId = byteArrayOf(0xCB.toByte(), 0, 0, 0, 1)
        val server = ByteArrayInputStream(
            response(0xA0, hex("10 00 FF FF"), connectionId) +
                response(0x90, bytesHeader(0x48, "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Ann".toByteArray())) +
                response(0xA0, bytesHeader(0x49, "\r\nTEL;TYPE=CELL:+1 555 0100\r\nEND:VCARD\r\n".toByteArray())) +
                response(0xA0),
        )
        val sent = ByteArrayOutputStream()
        val contacts = PbapClient { server to sent }.pullPhonebook()

        assertEquals(listOf(Contact("Ann", listOf(Phone("Mobile", "+1 555 0100")))), contacts)
        assertEquals(listOf(0x80, 0x83, 0x83, 0x81), opcodes(sent.toByteArray()))
    }

    /** Opcodes of each OBEX packet the client sent: connect, GET, GET continue, disconnect. */
    private fun opcodes(out: ByteArray): List<Int> {
        val result = mutableListOf<Int>()
        var i = 0
        while (i < out.size) {
            result += out[i].toInt() and 0xFF
            i += ((out[i + 1].toInt() and 0xFF) shl 8) or (out[i + 2].toInt() and 0xFF)
        }
        return result
    }
}
