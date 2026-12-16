package dev.wristbridge.ams

import dev.wristbridge.ble.LinkState
import dev.wristbridge.ble.PhoneLink
import dev.wristbridge.ble.Uuids
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Reads now-playing state from the iPhone and sends media commands (Apple Media Service). */
class AmsClient(private val link: PhoneLink) {
    private val _nowPlaying = MutableStateFlow(NowPlaying.EMPTY)
    val nowPlaying: StateFlow<NowPlaying> = _nowPlaying

    private var scope: CoroutineScope? = null
    private var jobs = emptyList<Job>()

    fun start(scope: CoroutineScope) {
        this.scope = scope
        active = this
        jobs = listOf(
            scope.launch {
                link.state.collect { state ->
                    if (state is LinkState.Connected && Uuids.AMS_SERVICE in state.services) {
                        link.enableNotifications(Uuids.AMS_ENTITY_UPDATE)
                        link.write(Uuids.AMS_ENTITY_UPDATE, subscribeTrack())
                        link.write(Uuids.AMS_ENTITY_UPDATE, subscribePlayer())
                    } else {
                        _nowPlaying.value = NowPlaying.EMPTY
                    }
                }
            },
            scope.launch {
                link.notifications.collect { (uuid, bytes) ->
                    if (uuid == Uuids.AMS_ENTITY_UPDATE) {
                        _nowPlaying.value = applyUpdate(_nowPlaying.value, bytes).copy(elapsedAtMs = System.currentTimeMillis())
                    }
                }
            },
        )
    }

    fun stop() {
        jobs.forEach { it.cancel() }
        if (active === this) active = null
    }

    fun send(commandId: Int) {
        scope?.launch { link.write(Uuids.AMS_REMOTE_COMMAND, command(commandId)) }
    }

    companion object {
        /** The running client, for the tile and system media controls. */
        @Volatile var active: AmsClient? = null
    }
}
