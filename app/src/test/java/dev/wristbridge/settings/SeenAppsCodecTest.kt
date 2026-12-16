package dev.wristbridge.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SeenAppsCodecTest {
    @Test
    fun `round trips app ids and names`() {
        val apps = mapOf("com.apple.MobileSMS" to "Messages", "net.whatsapp.WhatsApp" to "WhatsApp")
        assertEquals(apps, decodeSeenApps(encodeSeenApps(apps)))
    }

    @Test
    fun `names containing separators survive`() {
        val apps = mapOf("a.b" to "Name | with = odd ; chars")
        assertEquals(apps, decodeSeenApps(encodeSeenApps(apps)))
    }

    @Test
    fun `malformed entries are skipped`() {
        assertEquals(emptyMap<String, String>(), decodeSeenApps(setOf("no-separator")))
    }
}
