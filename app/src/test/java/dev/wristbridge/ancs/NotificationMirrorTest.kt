package dev.wristbridge.ancs

import dev.wristbridge.ancs.NotificationEvent.Companion.ADDED
import dev.wristbridge.ancs.NotificationEvent.Companion.FLAG_PRE_EXISTING
import dev.wristbridge.ancs.NotificationEvent.Companion.MODIFIED
import dev.wristbridge.ancs.NotificationEvent.Companion.REMOVED
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationMirrorTest {
    private class FakePoster : Poster {
        val posted = mutableListOf<MirroredNotification>()
        val cancelled = mutableListOf<String>()
        override fun post(n: MirroredNotification) { posted += n }
        override fun cancel(key: String) { cancelled += key }
    }

    private val poster = FakePoster()
    private var muted = emptySet<String>()
    private val mirror = NotificationMirror(poster) { muted }

    private fun attrs(uid: Long, title: String = "Alice", appId: String = "com.apple.MobileSMS", message: String = "Hi") =
        AncsResponse.NotificationAttrs(
            uid,
            mapOf(0 to appId, 1 to title, 2 to "", 3 to message, 5 to "20261216T183405", 6 to "", 7 to "Clear"),
        )

    @Test
    fun `IncomingCall category is never fetched or posted`() {
        assertNull(mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.INCOMING_CALL, 1)))
        mirror.onAttrs(attrs(1), "Phone")
        assertTrue(poster.posted.isEmpty())
    }

    @Test
    fun `Added then attrs posts once with correct fields`() {
        assertEquals(Request.FetchAttrs(5), mirror.onEvent(NotificationEvent(ADDED, 0x10, AncsCategory.SOCIAL, 5)))
        mirror.onAttrs(attrs(5), "Messages")
        val n = poster.posted.single()
        assertEquals("com.apple.MobileSMS", n.appId)
        assertEquals("Messages", n.appName)
        assertEquals("Alice", n.title)
        assertEquals("Hi", n.body)
        assertEquals(LocalDateTime.of(2026, 12, 16, 18, 34, 5), n.time)
        assertEquals(AncsCategory.SOCIAL, n.category)
        assertEquals(false, n.silent)
        assertNull(n.positiveLabel)
        assertEquals("Clear", n.negativeLabel)
        assertEquals(5L, n.uid)
    }

    @Test
    fun `Removed before attrs arrive posts nothing`() {
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 5))
        mirror.onEvent(NotificationEvent(REMOVED, 0, AncsCategory.SOCIAL, 5))
        mirror.onAttrs(attrs(5), "Messages")
        assertTrue(poster.posted.isEmpty())
    }

    @Test
    fun `Removed after post cancels by key`() {
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 5))
        mirror.onAttrs(attrs(5), "Messages")
        mirror.onEvent(NotificationEvent(REMOVED, 0, AncsCategory.SOCIAL, 5))
        assertEquals(listOf(poster.posted.single().key), poster.cancelled)
    }

    @Test
    fun `PreExisting posts silent`() {
        mirror.onEvent(NotificationEvent(ADDED, FLAG_PRE_EXISTING, AncsCategory.SOCIAL, 5))
        mirror.onAttrs(attrs(5), "Messages")
        assertEquals(true, poster.posted.single().silent)
    }

    @Test
    fun `Modified reposts silently`() {
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 5))
        mirror.onAttrs(attrs(5), "Messages")
        mirror.onEvent(NotificationEvent(MODIFIED, 0, AncsCategory.SOCIAL, 5))
        mirror.onAttrs(attrs(5), "Messages")
        assertEquals(listOf(false, true), poster.posted.map { it.silent })
    }

    @Test
    fun `reconnect with new UIDs for same notification does not repost or buzz`() {
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 5))
        mirror.onAttrs(attrs(5), "Messages")
        mirror.onDisconnect()

        assertEquals(Request.FetchAttrs(900), mirror.onEvent(NotificationEvent(ADDED, FLAG_PRE_EXISTING, AncsCategory.SOCIAL, 900)))
        mirror.onAttrs(attrs(900), "Messages")
        assertEquals(1, poster.posted.size)

        mirror.onEvent(NotificationEvent(REMOVED, 0, AncsCategory.SOCIAL, 900))
        assertEquals(listOf(poster.posted.single().key), poster.cancelled)
    }

    @Test
    fun `muted appId is not posted`() {
        muted = setOf("com.apple.MobileSMS")
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 5))
        mirror.onAttrs(attrs(5), "Messages")
        assertTrue(poster.posted.isEmpty())
    }

    @Test
    fun `empty app id falls back to category label`() {
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.MISSED_CALL, 5))
        mirror.onAttrs(attrs(5, appId = ""), null)
        assertEquals("Missed call", poster.posted.single().appName)
    }

    @Test
    fun `Modified with changed title replaces the old notification`() {
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 5))
        mirror.onAttrs(attrs(5, title = "Alice"), "Messages")
        val oldKey = poster.posted.single().key
        mirror.onEvent(NotificationEvent(MODIFIED, 0, AncsCategory.SOCIAL, 5))
        mirror.onAttrs(attrs(5, title = "Alice (2 messages)"), "Messages")
        assertEquals(listOf(oldKey), poster.cancelled)

        mirror.onEvent(NotificationEvent(REMOVED, 0, AncsCategory.SOCIAL, 5))
        assertEquals(listOf(oldKey, poster.posted.last().key), poster.cancelled)
    }

    @Test
    fun `notifications cleared on iPhone while disconnected are removed after reconnect settles`() {
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 1))
        mirror.onAttrs(attrs(1, title = "Kept"), "Messages")
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 2))
        mirror.onAttrs(attrs(2, title = "Gone"), "Messages")
        val goneKey = poster.posted.last().key
        mirror.onDisconnect()

        mirror.onEvent(NotificationEvent(ADDED, FLAG_PRE_EXISTING, AncsCategory.SOCIAL, 77))
        mirror.onAttrs(attrs(77, title = "Kept"), "Messages")
        mirror.onReconnectSettled()

        assertEquals(listOf(goneKey), poster.cancelled)
    }

    @Test
    fun `settle waits while attributes are still pending`() {
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 1))
        mirror.onAttrs(attrs(1), "Messages")
        mirror.onDisconnect()
        mirror.onEvent(NotificationEvent(ADDED, FLAG_PRE_EXISTING, AncsCategory.SOCIAL, 9))
        assertEquals(true, mirror.hasPending())
    }

    @Test
    fun `two messages from the same sender in the same second both show`() {
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 1))
        mirror.onAttrs(attrs(1, message = "Are you coming?"), "Messages")
        mirror.onEvent(NotificationEvent(ADDED, 0, AncsCategory.SOCIAL, 2))
        mirror.onAttrs(attrs(2, message = "Call me"), "Messages")
        assertEquals(2, poster.posted.map { it.key }.distinct().size)
    }
}
