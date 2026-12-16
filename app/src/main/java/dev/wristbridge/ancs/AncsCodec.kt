package dev.wristbridge.ancs

import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val CMD_GET_NOTIFICATION_ATTRIBUTES = 0
private const val CMD_GET_APP_ATTRIBUTES = 1
private const val CMD_PERFORM_NOTIFICATION_ACTION = 2

/** Attributes requested for every notification, in request (and response) order. */
val NOTIFICATION_ATTRS = listOf(
    AncsAttr.APP_IDENTIFIER, AncsAttr.TITLE, AncsAttr.SUBTITLE, AncsAttr.MESSAGE,
    AncsAttr.DATE, AncsAttr.POSITIVE_ACTION_LABEL, AncsAttr.NEGATIVE_ACTION_LABEL,
)
private val APP_ATTRS = listOf(AncsAttr.APP_DISPLAY_NAME)
private val MAX_LENGTHS = mapOf(AncsAttr.TITLE to 64, AncsAttr.SUBTITLE to 64, AncsAttr.MESSAGE to 512)

private fun ByteArrayOutputStream.u16(v: Int) { write(v and 0xFF); write(v shr 8 and 0xFF) }
private fun ByteArrayOutputStream.u32(v: Long) { repeat(4) { write((v shr (8 * it)).toInt() and 0xFF) } }
private fun ByteArray.u8(i: Int) = this[i].toInt() and 0xFF
private fun ByteArray.u16(i: Int) = u8(i) or (u8(i + 1) shl 8)
private fun ByteArray.u32(i: Int) = (0..3).fold(0L) { acc, k -> acc or (u8(i + k).toLong() shl (8 * k)) }

fun parseNotificationSource(b: ByteArray): NotificationEvent =
    NotificationEvent(eventId = b.u8(0), flags = b.u8(1), category = b.u8(2), uid = b.u32(4))

fun getNotificationAttributes(uid: Long): ByteArray = ByteArrayOutputStream().apply {
    write(CMD_GET_NOTIFICATION_ATTRIBUTES)
    u32(uid)
    NOTIFICATION_ATTRS.forEach { id ->
        write(id)
        MAX_LENGTHS[id]?.let { u16(it) }
    }
}.toByteArray()

fun getAppAttributes(appId: String): ByteArray = ByteArrayOutputStream().apply {
    write(CMD_GET_APP_ATTRIBUTES)
    write(appId.toByteArray())
    write(0)
    APP_ATTRS.forEach { write(it) }
}.toByteArray()

fun performAction(uid: Long, positive: Boolean): ByteArray = ByteArrayOutputStream().apply {
    write(CMD_PERFORM_NOTIFICATION_ACTION)
    u32(uid)
    write(if (positive) 0 else 1)
}.toByteArray()

private val ANCS_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

fun parseAncsDate(s: String): LocalDateTime? = runCatching { LocalDateTime.parse(s, ANCS_DATE) }.getOrNull()

/** Data Source responses may span several GATT notifications; feed chunks until a full response returns. */
class DataSourceAssembler {
    private var buffer = ByteArray(0)

    fun feed(chunk: ByteArray): AncsResponse? {
        buffer += chunk
        return tryParse()
    }

    /** Every complete response in the buffer after adding [chunk]; iOS can pack two into one notification. */
    fun feedAll(chunk: ByteArray): List<AncsResponse> {
        buffer += chunk
        return generateSequence { tryParse() }.toList()
    }

    fun reset() {
        buffer = ByteArray(0)
    }

    private fun tryParse(): AncsResponse? {
        if (buffer.isEmpty()) return null
        return when (buffer.u8(0)) {
            CMD_GET_NOTIFICATION_ATTRIBUTES -> {
                if (buffer.size < 5) return null
                val (attrs, end) = readTuples(5, NOTIFICATION_ATTRS.size) ?: return null
                consume(end, AncsResponse.NotificationAttrs(buffer.u32(1), attrs))
            }
            CMD_GET_APP_ATTRIBUTES -> {
                val nul = buffer.indexOfFirst { it == 0.toByte() }.takeIf { it > 0 } ?: return null
                val appId = String(buffer, 1, nul - 1)
                val (attrs, end) = readTuples(nul + 1, APP_ATTRS.size) ?: return null
                consume(end, AncsResponse.AppAttrs(appId, attrs))
            }
            else -> null.also { reset() } // unknown or out-of-sync data: drop it
        }
    }

    private fun readTuples(start: Int, count: Int): Pair<Map<Int, String>, Int>? {
        var i = start
        val attrs = mutableMapOf<Int, String>()
        repeat(count) {
            if (buffer.size < i + 3) return null
            val len = buffer.u16(i + 1)
            if (buffer.size < i + 3 + len) return null
            attrs[buffer.u8(i)] = String(buffer, i + 3, len)
            i += 3 + len
        }
        return attrs to i
    }

    private fun consume(end: Int, response: AncsResponse): AncsResponse {
        buffer = buffer.copyOfRange(end, buffer.size)
        return response
    }
}
