package dev.wristbridge.pbap

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Contact(val name: String, val numbers: List<Phone>)

data class CallEntry(val name: String?, val number: String, val type: String, val time: LocalDateTime?)

/** Pulls the iPhone's phonebook and call history over PBAP. [open] returns a fresh RFCOMM stream pair. */
class PbapClient(private val open: () -> Pair<InputStream, OutputStream>) {

    suspend fun pullPhonebook(): List<Contact> = parseVCards(pull("telecom/pb.vcf"))
        .filter { it.phones.isNotEmpty() || it.name.isNotBlank() }
        .map { Contact(it.name.ifBlank { it.phones.first().number }, it.phones) }

    suspend fun pullCallHistory(): List<CallEntry> = parseVCards(pull("telecom/cch.vcf")).mapNotNull { e ->
        val number = e.phones.firstOrNull()?.number ?: return@mapNotNull null
        CallEntry(e.name.ifBlank { null }, number, e.callType ?: "unknown", e.callTime)
    }

    private suspend fun pull(name: String): String = withContext(Dispatchers.IO) {
        val (input, output) = open()
        output.write(Obex.connect(PBAP_TARGET))
        val connected = Obex.parseResponse(Obex.readPacket(input), isConnect = true)
        if (connected.code != Obex.OK) throw IOException("PBAP connect refused: 0x%02X".format(connected.code))
        val connectionId = connected.headers[Obex.HEADER_CONNECTION_ID] ?: throw IOException("PBAP: no connection id")

        // Application parameter Format (0x07) = 0x01: vCard 3.0.
        output.write(Obex.get(connectionId, name, "x-bt/phonebook", byteArrayOf(0x07, 0x01, 0x01)))
        val body = java.io.ByteArrayOutputStream()
        while (true) {
            val r = Obex.parseResponse(Obex.readPacket(input))
            r.headers[Obex.HEADER_BODY]?.let { body.write(it) }
            r.headers[Obex.HEADER_END_OF_BODY]?.let { body.write(it) }
            when (r.code) {
                Obex.CONTINUE -> output.write(Obex.getContinue(connectionId))
                Obex.OK -> break
                else -> throw IOException("PBAP GET $name failed: 0x%02X".format(r.code))
            }
        }
        output.write(Obex.disconnect(connectionId))
        runCatching { Obex.readPacket(input) }
        body.toString(Charsets.UTF_8.name())
    }
}
