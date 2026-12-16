package dev.wristbridge.ancs

import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AncsCodecTest {
    private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    private fun tuple(out: ByteArrayOutputStream, id: Int, value: String) {
        val v = value.toByteArray()
        out.write(id); out.write(v.size and 0xFF); out.write(v.size shr 8); out.write(v)
    }

    private fun attrsResponse(uid: Int, values: Map<Int, String>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0)
        out.write(byteArrayOf(uid.toByte(), (uid shr 8).toByte(), (uid shr 16).toByte(), (uid shr 24).toByte()))
        NOTIFICATION_ATTRS.forEach { tuple(out, it, values[it] ?: "") }
        return out.toByteArray()
    }

    private val sms = mapOf(
        0 to "com.apple.MobileSMS", 1 to "Alice", 2 to "", 3 to "Hi 👋",
        5 to "20261216T183405", 6 to "", 7 to "Clear",
    )

    @Test
    fun `parseNotificationSource decodes all fields`() {
        assertEquals(NotificationEvent(0, 0x18, 4, 42), parseNotificationSource(hex("00 18 04 01 2A 00 00 00")))
    }

    @Test
    fun `parseNotificationSource reads uid as unsigned`() {
        assertEquals(0xFFFFFFFFL, parseNotificationSource(hex("02 00 00 01 FF FF FF FF")).uid)
    }

    @Test
    fun `getNotificationAttributes requests app id title subtitle message date and actions`() {
        assertArrayEquals(
            hex("00 2A 00 00 00 00 01 40 00 02 40 00 03 00 02 05 06 07"),
            getNotificationAttributes(42),
        )
    }

    @Test
    fun `getAppAttributes requests display name with NUL terminated id`() {
        assertArrayEquals(hex("01 61 62 00 00"), getAppAttributes("ab"))
    }

    @Test
    fun `performAction encodes negative action`() {
        assertArrayEquals(hex("02 2A 00 00 00 01"), performAction(42, positive = false))
    }

    @Test
    fun `assembler returns complete response in one chunk`() {
        val result = DataSourceAssembler().feed(attrsResponse(42, sms))
        assertEquals(AncsResponse.NotificationAttrs(42, sms), result)
    }

    @Test
    fun `assembler reassembles response split across three chunks`() {
        val bytes = attrsResponse(42, sms)
        val assembler = DataSourceAssembler()
        assertNull(assembler.feed(bytes.copyOfRange(0, 10)))
        assertNull(assembler.feed(bytes.copyOfRange(10, 30)))
        assertEquals(AncsResponse.NotificationAttrs(42, sms), assembler.feed(bytes.copyOfRange(30, bytes.size)))
    }

    @Test
    fun `assembler handles zero-length attribute`() {
        val result = DataSourceAssembler().feed(attrsResponse(7, emptyMap())) as AncsResponse.NotificationAttrs
        assertEquals("", result.attrs[1])
    }

    @Test
    fun `assembler is ready for the next response after one completes`() {
        val assembler = DataSourceAssembler()
        assembler.feed(attrsResponse(1, sms))
        assertEquals(AncsResponse.NotificationAttrs(2, sms), assembler.feed(attrsResponse(2, sms)))
    }

    @Test
    fun `assembler decodes app attributes`() {
        val out = ByteArrayOutputStream()
        out.write(1); out.write("com.apple.MobileSMS".toByteArray()); out.write(0)
        tuple(out, 0, "Messages")
        assertEquals(
            AncsResponse.AppAttrs("com.apple.MobileSMS", mapOf(0 to "Messages")),
            DataSourceAssembler().feed(out.toByteArray()),
        )
    }

    @Test
    fun `parseAncsDate parses ANCS timestamp`() {
        assertEquals(LocalDateTime.of(2026, 12, 16, 18, 34, 5), parseAncsDate("20261216T183405"))
    }

    @Test
    fun `parseAncsDate returns null for garbage`() {
        assertNull(parseAncsDate("yesterday"))
    }

    @Test
    fun `assembler returns both responses when they share a chunk`() {
        val both = attrsResponse(1, sms) + attrsResponse(2, sms)
        assertEquals(listOf(1L, 2L), DataSourceAssembler().feedAll(both).map { (it as AncsResponse.NotificationAttrs).uid })
    }
}
