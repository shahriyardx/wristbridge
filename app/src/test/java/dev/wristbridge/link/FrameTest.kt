package dev.wristbridge.link

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class FrameTest {
    private fun fixture(name: String): ByteArray =
        javaClass.classLoader!!.getResource(name)!!.readText().trim().split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun `encode HELLO matches fixture`() {
        val bytes = fixture("hello.hex")
        val payload = bytes.copyOfRange(5, bytes.size)
        assertArrayEquals(bytes, Frame(FrameType.HELLO, payload).encode())
    }

    @Test
    fun `decodes HELLO fixture payload`() {
        val frame = FrameAssembler().feed(fixture("hello.hex")).single()
        assertEquals(FrameType.HELLO, frame.type)
        val json = frame.json()
        assertEquals(1, json.getInt("v"))
        assertEquals(83, json.getInt("battery"))
    }

    @Test
    fun `assembler joins frame split in three chunks`() {
        val bytes = fixture("health_batch.hex")
        val assembler = FrameAssembler()
        assertEquals(0, assembler.feed(bytes.copyOfRange(0, 3)).size)
        assertEquals(0, assembler.feed(bytes.copyOfRange(3, 40)).size)
        val frame = assembler.feed(bytes.copyOfRange(40, bytes.size)).single()
        assertEquals(FrameType.HEALTH_BATCH, frame.type)
        assertEquals(1250, frame.json().getInt("last"))
    }

    @Test
    fun `assembler returns two frames from one chunk`() {
        val a = Frame.json(FrameType.HEALTH_ACK, JSONObject().put("upTo", 5)).encode()
        val b = Frame.json(FrameType.FIND_PHONE, JSONObject()).encode()
        val frames = FrameAssembler().feed(a + b)
        assertEquals(listOf(FrameType.HEALTH_ACK, FrameType.FIND_PHONE), frames.map { it.type })
    }

    @Test
    fun `chunks respect max size and reassemble`() {
        val frame = Frame(FrameType.FILE_CHUNK, ByteArray(1000) { it.toByte() })
        val chunks = frame.chunks(182)
        assertEquals(true, chunks.all { it.size <= 182 })
        val assembler = FrameAssembler()
        val out = chunks.flatMap { assembler.feed(it) }.single()
        assertArrayEquals(frame.payload, out.payload)
    }

    @Test
    fun `assembler drops a frame header claiming an absurd length`() {
        val bogus = byteArrayOf(0x01, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x7F)
        val assembler = FrameAssembler()
        assertEquals(0, assembler.feed(bogus).size)
        val next = Frame.json(FrameType.FIND_PHONE, JSONObject()).encode()
        assertEquals(listOf(FrameType.FIND_PHONE), assembler.feed(next).map { it.type })
    }
}
