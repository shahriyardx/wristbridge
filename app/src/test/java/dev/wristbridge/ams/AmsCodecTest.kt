package dev.wristbridge.ams

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class AmsCodecTest {
    private fun update(entity: Int, attr: Int, flags: Int, value: String) =
        byteArrayOf(entity.toByte(), attr.toByte(), flags.toByte()) + value.toByteArray()

    @Test
    fun `applyUpdate Track Title`() {
        val np = applyUpdate(NowPlaying.EMPTY, update(2, 2, 0, "Espresso"))
        assertEquals("Espresso", np.title)
    }

    @Test
    fun `applyUpdate Track Artist Album Duration`() {
        var np = applyUpdate(NowPlaying.EMPTY, update(2, 0, 0, "Sabrina Carpenter"))
        np = applyUpdate(np, update(2, 1, 0, "Short n' Sweet"))
        np = applyUpdate(np, update(2, 3, 0, "175.4"))
        assertEquals("Sabrina Carpenter", np.artist)
        assertEquals("Short n' Sweet", np.album)
        assertEquals(175.4, np.durationSec!!, 0.001)
    }

    @Test
    fun `applyUpdate PlaybackInfo sets state and elapsed`() {
        val np = applyUpdate(NowPlaying.EMPTY, update(0, 1, 0, "1,1.0,12.5"))
        assertEquals(NowPlaying.PLAYING, np.state)
        assertEquals(12.5, np.elapsedSec!!, 0.001)
    }

    @Test
    fun `applyUpdate Player Name and Volume`() {
        var np = applyUpdate(NowPlaying.EMPTY, update(0, 0, 0, "Spotify"))
        np = applyUpdate(np, update(0, 2, 0, "0.75"))
        assertEquals("Spotify", np.player)
        assertEquals(0.75f, np.volume!!, 0.001f)
    }

    @Test
    fun `applyUpdate truncated flag keeps value`() {
        val np = applyUpdate(NowPlaying.EMPTY, update(2, 2, 1, "A very long tit"))
        assertEquals("A very long tit", np.title)
    }

    @Test
    fun `applyUpdate ignores malformed update`() {
        assertEquals(NowPlaying.EMPTY, applyUpdate(NowPlaying.EMPTY, byteArrayOf(2)))
    }

    @Test
    fun `subscribeTrack bytes`() {
        assertArrayEquals(byteArrayOf(2, 0, 1, 2, 3), subscribeTrack())
    }

    @Test
    fun `subscribePlayer bytes`() {
        assertArrayEquals(byteArrayOf(0, 0, 1, 2), subscribePlayer())
    }

    @Test
    fun `command encodes id`() {
        assertArrayEquals(byteArrayOf(2), command(AmsCommand.TOGGLE_PLAY_PAUSE))
    }

    @Test
    fun `whitespace-only player and title count as nothing playing`() {
        var np = applyUpdate(NowPlaying.EMPTY, update(0, 0, 0, " "))
        np = applyUpdate(np, update(2, 2, 0, ""))
        assertEquals(true, np.isEmpty)
    }

    @Test
    fun `player without a track counts as nothing playing`() {
        val np = applyUpdate(NowPlaying.EMPTY, update(0, 0, 0, "Music"))
        assertEquals(true, np.isEmpty)
    }

    @Test
    fun `only PlaybackInfo moves the elapsed timestamp`() {
        var np = applyUpdate(NowPlaying.EMPTY, update(0, 1, 0, "1,1.0,30.0"), nowMs = 1_000)
        np = applyUpdate(np, update(0, 2, 0, "0.5"), nowMs = 9_000)
        assertEquals(1_000L, np.elapsedAtMs)
    }
}
