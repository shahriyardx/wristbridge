package dev.wristbridge.pbap

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class Phone(val label: String, val number: String)

data class VCardEntry(val name: String, val phones: List<Phone>, val callType: String?, val callTime: LocalDateTime?)

private val CALL_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
private val PHONE_LABELS = mapOf("CELL" to "Mobile", "IPHONE" to "iPhone", "HOME" to "Home", "WORK" to "Work", "MAIN" to "Main")

/** Parses PBAP vCards (2.1 or 3.0), including folded lines and quoted-printable UTF-8. */
fun parseVCards(text: String): List<VCardEntry> {
    val entries = mutableListOf<VCardEntry>()
    var props = mutableListOf<Pair<String, String>>()
    for (line in logicalLines(text)) {
        val colon = line.indexOf(':')
        if (colon < 0) continue
        val key = line.substring(0, colon)
        val value = line.substring(colon + 1)
        when {
            key.equals("BEGIN", true) -> props = mutableListOf()
            key.equals("END", true) -> entries += toEntry(props)
            else -> props += key to value
        }
    }
    return entries
}

private fun logicalLines(text: String): List<String> {
    val lines = mutableListOf<String>()
    for (raw in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
        val last = lines.lastOrNull()
        when {
            // Quoted-printable soft line break: "=" at the end continues on the next line.
            last != null && last.contains("QUOTED-PRINTABLE", true) && last.endsWith("=") ->
                lines[lines.lastIndex] = last.dropLast(1) + raw
            // RFC folding: a line starting with whitespace continues the previous one.
            last != null && (raw.startsWith(" ") || raw.startsWith("\t")) ->
                lines[lines.lastIndex] = last + raw.substring(1)
            raw.isNotEmpty() -> lines += raw
        }
    }
    return lines
}

private fun toEntry(props: List<Pair<String, String>>): VCardEntry {
    var fn: String? = null
    var n: String? = null
    val phones = mutableListOf<Phone>()
    var callType: String? = null
    var callTime: LocalDateTime? = null
    for ((key, raw) in props) {
        val parts = key.split(';')
        val name = parts[0].uppercase()
        val params = parts.drop(1).flatMap { p -> p.substringAfter('=').split(',') + p.substringBefore('=') }.map { it.uppercase() }
        val value = decode(raw, parts.drop(1))
        when (name) {
            "FN" -> fn = unescape(value)
            "N" -> n = value
            "TEL" -> if (value.isNotBlank()) {
                val label = params.firstNotNullOfOrNull { PHONE_LABELS[it] } ?: "Phone"
                phones += Phone(label, value.trim())
            }
            "X-IRMC-CALL-DATETIME" -> {
                callType = params.firstOrNull { it in setOf("MISSED", "RECEIVED", "DIALED") }?.lowercase()
                callTime = runCatching { LocalDateTime.parse(value.trim().removeSuffix("Z"), CALL_TIME) }.getOrNull()
            }
        }
    }
    val fromN = n?.split(';')?.let { listOf(it.getOrNull(1), it.getOrNull(0)) }
        ?.filterNot { it.isNullOrBlank() }?.joinToString(" ") { unescape(it!!) }
    return VCardEntry(fn?.takeIf { it.isNotBlank() } ?: fromN.orEmpty(), phones, callType, callTime)
}

private fun decode(value: String, params: List<String>): String {
    // vCard 2.1 also allows the bare form ";QUOTED-PRINTABLE".
    if (params.none { it.equals("ENCODING=QUOTED-PRINTABLE", true) || it.equals("QUOTED-PRINTABLE", true) }) return value
    val charset = params.firstOrNull { it.startsWith("CHARSET=", true) }?.substringAfter('=')
        ?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
    val out = ByteArrayOutputStream()
    var i = 0
    while (i < value.length) {
        val c = value[i]
        val hex = if (c == '=' && i + 2 <= value.lastIndex) value.substring(i + 1, i + 3).toIntOrNull(16) else null
        if (hex != null) {
            out.write(hex)
            i += 3
        } else {
            out.write(c.code)
            i++
        }
    }
    return out.toString(charset.name())
}

private fun unescape(s: String) = s.replace("\\,", ",").replace("\\;", ";").replace("\\n", " ").replace("\\\\", "\\")
