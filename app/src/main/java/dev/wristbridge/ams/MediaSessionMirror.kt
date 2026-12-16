package dev.wristbridge.ams

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState

/** Exposes iPhone playback as a local media session so the watch's own media controls work. */
class MediaSessionMirror(context: Context, private val client: AmsClient) {
    private val session = MediaSession(context, "WristBridge").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() = client.send(AmsCommand.PLAY)
            override fun onPause() = client.send(AmsCommand.PAUSE)
            override fun onSkipToNext() = client.send(AmsCommand.NEXT_TRACK)
            override fun onSkipToPrevious() = client.send(AmsCommand.PREVIOUS_TRACK)
        })
    }

    fun update(np: NowPlaying) {
        if (np.isEmpty) {
            session.isActive = false
            return
        }
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, np.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, np.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, np.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, ((np.durationSec ?: 0.0) * 1000).toLong())
                .build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS,
                )
                .setState(
                    if (np.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    ((np.elapsedSec ?: 0.0) * 1000).toLong(),
                    np.rate,
                    np.elapsedAtMs,
                )
                .build(),
        )
        session.isActive = true
    }

    fun release() = session.release()
}
