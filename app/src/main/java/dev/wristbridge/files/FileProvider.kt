package dev.wristbridge.files

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** A plain file name inside the app folder, or null for anything that could escape it. */
fun safeAppName(name: String): String? =
    name.takeIf { it.isNotBlank() && '/' !in it && '\\' !in it && it != "." && it != ".." }

data class FileItem(val id: String, val name: String, val size: Long, val mime: String, val date: Long)

/**
 * The watch's files as the iPhone sees them: photos, videos and audio from MediaStore, plus the app's own
 * WristBridge folder. Ids are "ms:img:<id>", "ms:vid:<id>", "ms:aud:<id>" or "app:<name>".
 */
class FileProvider(private val context: Context) {
    private val appDir = File(context.filesDir, "WristBridge").apply { mkdirs() }

    private val collections = mapOf(
        "img" to MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
        "vid" to MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
        "aud" to MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
    )

    fun list(page: Int, pageSize: Int = 30): Pair<List<FileItem>, Int?> {
        val all = (mediaItems() + appItems()).sortedByDescending { it.date }
        val from = page * pageSize
        val items = all.drop(from).take(pageSize)
        return items to (page + 1).takeIf { from + pageSize < all.size }
    }

    fun item(id: String): FileItem? = (mediaItems() + appItems()).firstOrNull { it.id == id }

    fun open(id: String): InputStream? = when {
        id.startsWith("app:") -> safeAppName(id.removePrefix("app:"))?.let { File(appDir, it) }?.takeIf { it.isFile }?.inputStream()
        else -> uri(id)?.let { runCatching { context.contentResolver.openInputStream(it) }.getOrNull() }
    }

    /** Images and videos go to the Gallery (Pictures/ or Movies/WristBridge); anything else to the app folder. */
    fun create(name: String, mime: String): Created {
        val collection = when {
            mime.startsWith("image/") -> "img" to "Pictures/WristBridge"
            mime.startsWith("video/") -> "vid" to "Movies/WristBridge"
            else -> null
        }
        if (collection == null) {
            val file = File(appDir, safeAppName(name.substringAfterLast('/')) ?: "file")
            return Created("app:${file.name}", file.outputStream()) { ok -> if (!ok) file.delete() }
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, collection.second)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collections.getValue(collection.first), values) ?: error("MediaStore insert failed")
        val out = resolver.openOutputStream(uri) ?: error("cannot open $uri")
        return Created("ms:${collection.first}:${ContentUris.parseId(uri)}", out) { ok ->
            if (ok) resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            else resolver.delete(uri, null, null)
        }
    }

    /** Only the app's own files and media it created can be deleted without asking on the watch. */
    fun delete(id: String): Boolean = when {
        id.startsWith("app:") -> safeAppName(id.removePrefix("app:"))?.let { File(appDir, it).delete() } ?: false
        else -> uri(id)?.let { runCatching { context.contentResolver.delete(it, null, null) > 0 }.getOrDefault(false) } ?: false
    }

    class Created(val id: String, val output: OutputStream, val complete: (ok: Boolean) -> Unit)

    private fun uri(id: String): Uri? {
        val parts = id.split(':')
        if (parts.size != 3 || parts[0] != "ms") return null
        val base = collections[parts[1]] ?: return null
        return parts[2].toLongOrNull()?.let { ContentUris.withAppendedId(base, it) }
    }

    private fun mediaItems(): List<FileItem> = collections.flatMap { (kind, base) ->
        val projection = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.DATE_MODIFIED,
        )
        runCatching {
            context.contentResolver.query(base, projection, "${MediaStore.MediaColumns.IS_PENDING} = 0", null, null)?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(FileItem("ms:$kind:${c.getLong(0)}", c.getString(1) ?: "untitled", c.getLong(2), c.getString(3) ?: "application/octet-stream", c.getLong(4) * 1000))
                    }
                }
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun appItems(): List<FileItem> = appDir.listFiles().orEmpty().filter { it.isFile }.map {
        FileItem("app:${it.name}", it.name, it.length(), guessMime(it.name), it.lastModified())
    }

    private fun guessMime(name: String) =
        android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
}
