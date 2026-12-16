package dev.wristbridge.ams

data class NowPlaying(
    val player: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Double?,
    val state: Int,
    val rate: Float,
    val elapsedSec: Double?,
    /** Wall-clock millis when [elapsedSec] was reported (only PlaybackInfo updates move it). */
    val elapsedAtMs: Long,
    val volume: Float?,
) {
    val isPlaying get() = state == PLAYING
    val isEmpty get() = title.isBlank()

    companion object {
        const val PAUSED = 0
        const val PLAYING = 1
        const val REWINDING = 2
        const val FAST_FORWARDING = 3

        val EMPTY = NowPlaying("", "", "", "", null, PAUSED, 0f, null, 0L, null)
    }
}

object AmsCommand {
    const val PLAY = 0
    const val PAUSE = 1
    const val TOGGLE_PLAY_PAUSE = 2
    const val NEXT_TRACK = 3
    const val PREVIOUS_TRACK = 4
    const val VOLUME_UP = 5
    const val VOLUME_DOWN = 6
}

private const val ENTITY_PLAYER = 0
private const val ENTITY_TRACK = 2

private const val PLAYER_NAME = 0
private const val PLAYER_PLAYBACK_INFO = 1
private const val PLAYER_VOLUME = 2

private const val TRACK_ARTIST = 0
private const val TRACK_ALBUM = 1
private const val TRACK_TITLE = 2
private const val TRACK_DURATION = 3

fun subscribeTrack(): ByteArray = byteArrayOf(ENTITY_TRACK.toByte(), TRACK_ARTIST.toByte(), TRACK_ALBUM.toByte(), TRACK_TITLE.toByte(), TRACK_DURATION.toByte())

fun subscribePlayer(): ByteArray = byteArrayOf(ENTITY_PLAYER.toByte(), PLAYER_NAME.toByte(), PLAYER_PLAYBACK_INFO.toByte(), PLAYER_VOLUME.toByte())

fun command(id: Int): ByteArray = byteArrayOf(id.toByte())

/** Applies one Entity Update notification. Truncated values (flag bit 0) are kept as sent. */
fun applyUpdate(current: NowPlaying, b: ByteArray, nowMs: Long = 0L): NowPlaying {
    if (b.size < 3) return current
    val value = String(b, 3, b.size - 3)
    return when (b[0].toInt() to b[1].toInt()) {
        ENTITY_PLAYER to PLAYER_NAME -> current.copy(player = value)
        ENTITY_PLAYER to PLAYER_VOLUME -> current.copy(volume = value.toFloatOrNull())
        ENTITY_PLAYER to PLAYER_PLAYBACK_INFO -> {
            val parts = value.split(',')
            current.copy(
                state = parts.getOrNull(0)?.toIntOrNull() ?: current.state,
                rate = parts.getOrNull(1)?.toFloatOrNull() ?: current.rate,
                elapsedSec = parts.getOrNull(2)?.toDoubleOrNull(),
                elapsedAtMs = nowMs,
            )
        }
        ENTITY_TRACK to TRACK_ARTIST -> current.copy(artist = value)
        ENTITY_TRACK to TRACK_ALBUM -> current.copy(album = value)
        ENTITY_TRACK to TRACK_TITLE -> current.copy(title = value)
        ENTITY_TRACK to TRACK_DURATION -> current.copy(durationSec = value.toDoubleOrNull())
        else -> current
    }
}
