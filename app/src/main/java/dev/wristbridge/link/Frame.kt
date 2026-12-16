package dev.wristbridge.link

import java.io.ByteArrayOutputStream
import org.json.JSONObject

/** Message types shared with the iPhone app; see protocol/README.md. */
object FrameType {
    const val HELLO = 0x01
    const val HEALTH_AVAILABLE = 0x02
    const val HEALTH_REQUEST = 0x03
    const val HEALTH_BATCH = 0x04
    const val HEALTH_ACK = 0x05
    const val CAMERA_CMD = 0x10
    const val CAMERA_STATE = 0x11
    const val CAMERA_SHOT = 0x12
    const val PREVIEW_JPEG = 0x13
    const val FILES_LIST_REQ = 0x20
    const val FILES_LIST = 0x21
    const val FILE_GET = 0x22
    const val FILE_PUT_BEGIN = 0x23
    const val FILE_DELETE = 0x24
    const val FILE_RESULT = 0x25
    const val FILE_CHUNK = 0x26
    const val FILE_END = 0x27
    const val FIND_PHONE = 0x30
    const val FIND_WATCH = 0x31
    const val PHONE_BATTERY = 0x32
    const val SETTINGS_GET = 0x40
    const val SETTINGS = 0x41
    const val SETTINGS_SET = 0x42
}

/** type u8 | length u32 LE | payload. */
class Frame(val type: Int, val payload: ByteArray) {
    fun encode(): ByteArray {
        val n = payload.size
        return byteArrayOf(type.toByte(), n.toByte(), (n shr 8).toByte(), (n shr 16).toByte(), (n shr 24).toByte()) + payload
    }

    fun json(): JSONObject = JSONObject(String(payload, Charsets.UTF_8))

    /** Splits the encoded frame for GATT, where each write/notification is at most [maxChunk] bytes. */
    fun chunks(maxChunk: Int): List<ByteArray> = encode().toList().chunked(maxChunk) { it.toByteArray() }

    companion object {
        fun json(type: Int, obj: JSONObject) = Frame(type, obj.toString().toByteArray(Charsets.UTF_8))
    }
}

/** Rebuilds frames from GATT chunks; one chunk may hold part of a frame or several frames. */
class FrameAssembler {
    private val buffer = ByteArrayOutputStream()

    fun feed(chunk: ByteArray): List<Frame> {
        buffer.write(chunk)
        var data = buffer.toByteArray()
        val frames = mutableListOf<Frame>()
        while (data.size >= 5) {
            val length = (data[1].toLong() and 0xFF) or ((data[2].toLong() and 0xFF) shl 8) or
                ((data[3].toLong() and 0xFF) shl 16) or ((data[4].toLong() and 0xFF) shl 24)
            if (length > MAX_FRAME) {
                // A corrupt header would otherwise buffer forever; drop everything and resync on the next frame.
                data = ByteArray(0)
                break
            }
            if (data.size < 5 + length) break
            frames += Frame(data[0].toInt() and 0xFF, data.copyOfRange(5, 5 + length.toInt()))
            data = data.copyOfRange(5 + length.toInt(), data.size)
        }
        buffer.reset()
        buffer.write(data)
        return frames
    }

    fun reset() = buffer.reset()

    private companion object {
        const val MAX_FRAME = 1L shl 20
    }
}
