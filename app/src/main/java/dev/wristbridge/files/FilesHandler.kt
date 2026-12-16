package dev.wristbridge.files

import android.util.Log
import dev.wristbridge.link.Frame
import dev.wristbridge.link.FrameType
import dev.wristbridge.link.L2capServer
import dev.wristbridge.link.WatchGattServer
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * File manager protocol: listing, delete and control replies over GATT; file bytes over the bulk channel.
 * Sending to the watch: FILE_PUT_BEGIN → FILE_RESULT{received} → FILE_CHUNK… → FILE_END → FILE_RESULT{id}.
 * Getting from the watch: FILE_GET{id, offset} → FILE_CHUNK… → FILE_END{id, sha256}.
 */
class FilesHandler(
    private val provider: FileProvider,
    private val gatt: WatchGattServer,
    private val bulk: L2capServer,
    private val scope: CoroutineScope,
) {
    private class Upload(val name: String, val size: Long, val created: FileProvider.Created, val transfer: IncomingTransfer)

    private var upload: Upload? = null
    private var download: Job? = null

    fun start() {
        scope.launch {
            gatt.incoming.collect { frame ->
                when (frame.type) {
                    FrameType.FILES_LIST_REQ -> list(frame.json().optInt("page"))
                    FrameType.FILE_DELETE -> {
                        val id = frame.json().optString("id")
                        val ok = withContext(Dispatchers.IO) { provider.delete(id) }
                        result(id, ok, if (ok) null else "Only files sent from your iPhone can be deleted here")
                    }
                    FrameType.FILE_GET -> {
                        val json = frame.json()
                        download?.cancel()
                        download = scope.launch(Dispatchers.IO) { sendFile(json.optString("id"), json.optLong("offset")) }
                    }
                    FrameType.FILE_PUT_BEGIN -> beginUpload(frame.json())
                }
            }
        }
        scope.launch {
            bulk.frames.collect { frame ->
                when (frame.type) {
                    FrameType.FILE_CHUNK -> receiveChunk(frame.payload)
                    FrameType.FILE_END -> finishUpload(frame.json().optString("sha256"))
                }
            }
        }
    }

    private suspend fun list(page: Int) {
        val (items, next) = withContext(Dispatchers.IO) { provider.list(page) }
        val json = JSONObject()
            .put("items", JSONArray(items.map { JSONObject().put("id", it.id).put("name", it.name).put("size", it.size).put("mime", it.mime).put("date", it.date) }))
            .put("next", next ?: JSONObject.NULL)
        gatt.send(Frame.json(FrameType.FILES_LIST, json))
    }

    /** Streams from [offset]; the checksum always covers the whole file so a resumed copy can be verified. */
    private suspend fun sendFile(id: String, offset: Long) {
        val input = provider.open(id) ?: return result(id, false, "File not found")
        val digest = MessageDigest.getInstance("SHA-256")
        input.use {
            val buffer = ByteArray(CHUNK)
            var position = 0L
            while (true) {
                val n = it.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
                if (position + n > offset) {
                    val skip = (offset - position).coerceAtLeast(0).toInt()
                    if (!bulk.send(Frame(FrameType.FILE_CHUNK, chunkPayload(position + skip, buffer.copyOfRange(skip, n))))) return
                }
                position += n
            }
        }
        bulk.send(Frame.json(FrameType.FILE_END, JSONObject().put("id", id).put("sha256", digest.digest().toHex())))
    }

    private suspend fun beginUpload(json: JSONObject) {
        val name = json.optString("name")
        val size = json.optLong("size")
        val current = upload
        // Same file announced again after a drop: resume where we are.
        if (current != null && current.name == name && current.size == size && json.optLong("offset") > 0) {
            return gatt.send(Frame.json(FrameType.FILE_RESULT, JSONObject().put("id", "put").put("ok", true).put("received", current.transfer.received))).let {}
        }
        current?.let { withContext(Dispatchers.IO) { it.created.output.close(); it.created.complete(false) } }
        upload = runCatching {
            withContext(Dispatchers.IO) {
                val created = provider.create(name, json.optString("mime", "application/octet-stream"))
                Upload(name, size, created, IncomingTransfer(size, created.output))
            }
        }.onFailure { Log.w(TAG, "create failed", it) }.getOrNull()
        gatt.send(Frame.json(FrameType.FILE_RESULT, JSONObject().put("id", "put").put("ok", upload != null).put("received", 0)))
    }

    private suspend fun receiveChunk(payload: ByteArray) {
        val u = upload ?: return
        val (offset, data) = parseChunkPayload(payload)
        if (!withContext(Dispatchers.IO) { u.transfer.accept(offset, data) }) {
            Log.w(TAG, "chunk at $offset rejected, have ${u.transfer.received}")
        }
    }

    private suspend fun finishUpload(sha256: String) {
        val u = upload ?: return
        upload = null
        val ok = withContext(Dispatchers.IO) {
            val ok = u.transfer.finish(sha256)
            u.created.output.close()
            u.created.complete(ok)
            ok
        }
        result(u.created.id, ok, if (ok) null else "Transfer incomplete or corrupted")
    }

    private suspend fun result(id: String, ok: Boolean, error: String?) {
        gatt.send(Frame.json(FrameType.FILE_RESULT, JSONObject().put("id", id).put("ok", ok).put("error", error ?: JSONObject.NULL)))
    }

    private companion object {
        const val TAG = "FilesHandler"
        const val CHUNK = 16 * 1024
    }
}
