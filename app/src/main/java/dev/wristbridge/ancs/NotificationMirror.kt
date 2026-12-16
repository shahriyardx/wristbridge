package dev.wristbridge.ancs

import java.time.LocalDateTime

data class MirroredNotification(
    val key: String,
    val uid: Long,
    val appId: String,
    val appName: String,
    val title: String,
    val body: String,
    val time: LocalDateTime?,
    val category: Int,
    val silent: Boolean,
    val positiveLabel: String?,
    val negativeLabel: String?,
)

interface Poster {
    fun post(n: MirroredNotification)
    fun cancel(key: String)
}

sealed interface Request {
    data class FetchAttrs(val uid: Long) : Request
}

/**
 * Decides what iPhone notifications become on the watch. ANCS UIDs reset on every reconnect,
 * so posted notifications are keyed by content (app + title + date) to avoid duplicates.
 */
class NotificationMirror(private val poster: Poster, private val muted: () -> Set<String>) {
    private class Pending(val event: NotificationEvent, val modified: Boolean)

    private val pending = mutableMapOf<Long, Pending>()
    private val uidToKey = mutableMapOf<Long, String>()
    private val postedKeys = mutableSetOf<String>()
    /** Keys iOS re-announced since the last disconnect; null when not reconciling. */
    private var seenSinceReconnect: MutableSet<String>? = null

    fun onEvent(e: NotificationEvent): Request? {
        if (e.category == AncsCategory.INCOMING_CALL) return null // the system HFP call screen handles calls
        return when (e.eventId) {
            NotificationEvent.REMOVED -> {
                pending.remove(e.uid)
                uidToKey.remove(e.uid)?.let { key ->
                    postedKeys.remove(key)
                    poster.cancel(key)
                }
                null
            }
            else -> {
                pending[e.uid] = Pending(e, modified = e.eventId == NotificationEvent.MODIFIED)
                Request.FetchAttrs(e.uid)
            }
        }
    }

    fun onAttrs(a: AncsResponse.NotificationAttrs, appName: String?) {
        val p = pending.remove(a.uid) ?: return
        val appId = a.attrs[AncsAttr.APP_IDENTIFIER].orEmpty()
        if (appId in muted()) return
        val title = a.attrs[AncsAttr.TITLE].orEmpty()
        val date = a.attrs[AncsAttr.DATE].orEmpty()
        // The message is part of the key: two texts from one sender in the same second are different notifications.
        val key = "$appId|$title|$date|${a.attrs[AncsAttr.MESSAGE].orEmpty().hashCode()}"

        seenSinceReconnect?.add(key)
        val previousKey = uidToKey.put(a.uid, key)
        if (previousKey != null && previousKey != key) {
            // An edit changed the title, so the content key changed: replace, don't leave a ghost.
            postedKeys.remove(previousKey)
            poster.cancel(previousKey)
        }
        val alreadyShown = key in postedKeys
        if (alreadyShown && !p.modified) return

        val flags = p.event.flags
        poster.post(
            MirroredNotification(
                key = key,
                uid = a.uid,
                appId = appId,
                appName = appName?.takeIf { it.isNotEmpty() } ?: appId.ifEmpty { categoryLabel(p.event.category) },
                title = title,
                body = listOf(a.attrs[AncsAttr.SUBTITLE], a.attrs[AncsAttr.MESSAGE])
                    .filterNot { it.isNullOrEmpty() }.joinToString("\n"),
                time = parseAncsDate(date),
                category = p.event.category,
                silent = p.modified || flags and (NotificationEvent.FLAG_SILENT or NotificationEvent.FLAG_PRE_EXISTING) != 0,
                positiveLabel = a.attrs[AncsAttr.POSITIVE_ACTION_LABEL]?.takeIf { it.isNotEmpty() },
                negativeLabel = a.attrs[AncsAttr.NEGATIVE_ACTION_LABEL]?.takeIf { it.isNotEmpty() },
            ),
        )
        postedKeys += key
    }

    /** UIDs are only valid per connection; keep posted keys so reconnects don't re-buzz. */
    fun onDisconnect() {
        pending.clear()
        uidToKey.clear()
        seenSinceReconnect = mutableSetOf()
    }

    fun hasPending(): Boolean = pending.isNotEmpty()

    /** After the PreExisting burst: drop what was cleared on the iPhone while disconnected. */
    fun onReconnectSettled() {
        val seen = seenSinceReconnect ?: return
        (postedKeys - seen).forEach { poster.cancel(it) }
        postedKeys.retainAll(seen)
        seenSinceReconnect = null
    }

    fun uidFor(key: String): Long? = uidToKey.entries.firstOrNull { it.value == key }?.key

    private fun categoryLabel(category: Int) = when (category) {
        AncsCategory.MISSED_CALL -> "Missed call"
        AncsCategory.VOICEMAIL -> "Voicemail"
        else -> "iPhone"
    }
}
