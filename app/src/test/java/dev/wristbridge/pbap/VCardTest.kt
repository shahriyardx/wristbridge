package dev.wristbridge.pbap

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VCardTest {
    @Test
    fun `vCard 3_0 with two phone types`() {
        val text = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Alice Smith\r\nN:Smith;Alice;;;\r\n" +
            "TEL;TYPE=CELL:+44 7700 900123\r\nTEL;TYPE=HOME,VOICE:020 7946 0000\r\nEND:VCARD\r\n"
        val e = parseVCards(text).single()
        assertEquals("Alice Smith", e.name)
        assertEquals(listOf(Phone("Mobile", "+44 7700 900123"), Phone("Home", "020 7946 0000")), e.phones)
    }

    @Test
    fun `vCard 2_1 quoted-printable UTF-8 name with soft line break`() {
        val text = "BEGIN:VCARD\r\nVERSION:2.1\r\n" +
            "FN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=E5=BC=A0=\r\n=E4=B8=89\r\n" +
            "TEL;CELL:123\r\nEND:VCARD\r\n"
        assertEquals("张三", parseVCards(text).single().name)
    }

    @Test
    fun `folded line is unfolded`() {
        val text = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Muhammad Abdur\r\n  Rahim\r\nEND:VCARD\r\n"
        assertEquals("Muhammad Abdur Rahim", parseVCards(text).single().name)
    }

    @Test
    fun `name falls back to N given then family`() {
        val text = "BEGIN:VCARD\r\nVERSION:3.0\r\nN:Khan;Sadia;;;\r\nEND:VCARD\r\n"
        assertEquals("Sadia Khan", parseVCards(text).single().name)
    }

    @Test
    fun `call history entry has type and time`() {
        val text = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Mum\r\nTEL:+880 1711 000000\r\n" +
            "X-IRMC-CALL-DATETIME;MISSED:20261216T101500\r\nEND:VCARD\r\n"
        val e = parseVCards(text).single()
        assertEquals("missed", e.callType)
        assertEquals(LocalDateTime.of(2026, 12, 16, 10, 15), e.callTime)
    }

    @Test
    fun `entry without call fields has null call type`() {
        assertNull(parseVCards("BEGIN:VCARD\nFN:A\nEND:VCARD\n").single().callType)
    }

    @Test
    fun `vCard 2_1 bare QUOTED-PRINTABLE parameter is decoded`() {
        val text = "BEGIN:VCARD\r\nVERSION:2.1\r\nFN;CHARSET=UTF-8;QUOTED-PRINTABLE:=C3=A9lodie\r\nEND:VCARD\r\n"
        assertEquals("élodie", parseVCards(text).single().name)
    }

    @Test
    fun `malformed quoted-printable escape does not fail the whole phonebook`() {
        val text = "BEGIN:VCARD\r\nVERSION:2.1\r\nFN;ENCODING=QUOTED-PRINTABLE:A=ZZB\r\nEND:VCARD\r\n" +
            "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Bob\r\nEND:VCARD\r\n"
        val names = parseVCards(text).map { it.name }
        assertEquals(listOf("A=ZZB", "Bob"), names)
    }
}
