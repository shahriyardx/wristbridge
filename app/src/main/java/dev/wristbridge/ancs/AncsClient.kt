package dev.wristbridge.ancs

import dev.wristbridge.ble.LinkState
import dev.wristbridge.ble.PhoneLink
import dev.wristbridge.ble.Uuids
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Runs the ANCS protocol over [link] and feeds [mirror]. */
class AncsClient(
    private val link: PhoneLink,
    private val mirror: NotificationMirror,
    private val onAppSeen: (appId: String, name: String) -> Unit = { _, _ -> },
) {
    private val assembler = DataSourceAssembler()
    private val appNames = mutableMapOf<String, String>()
    private val waitingForName = mutableMapOf<String, MutableList<AncsResponse.NotificationAttrs>>()
    private var jobs = emptyList<Job>()
    private var scope: CoroutineScope? = null

    /** Control Point writes run here so the notification collector never waits on GATT. */
    private class Write(val bytes: ByteArray, val onFailure: (() -> Unit)? = null)
    private val writes = Channel<Write>(Channel.UNLIMITED)

    fun start(scope: CoroutineScope) {
        this.scope = scope
        active = this
        jobs = listOf(
            scope.launch {
                for (w in writes) {
                    if (link.write(Uuids.ANCS_CONTROL_POINT, w.bytes) != 0) w.onFailure?.invoke()
                }
            },
            scope.launch {
                // collectLatest: a state change cancels a pending settle, so a mid-burst drop can't clear notifications.
                link.state.collectLatest { state ->
                    if (state is LinkState.Connected && Uuids.ANCS_SERVICE in state.services) {
                        // Apple: subscribe to Data Source before Notification Source.
                        link.enableNotifications(Uuids.ANCS_DATA_SOURCE)
                        link.enableNotifications(Uuids.ANCS_NOTIFICATION_SOURCE)
                        // iOS replays existing notifications right after subscribing; once that burst
                        // is fully fetched, drop what was cleared on the iPhone while we were away.
                        delay(10_000)
                        while (mirror.hasPending()) delay(2_000)
                        mirror.onReconnectSettled()
                    } else {
                        reset()
                    }
                }
            },
            scope.launch {
                link.notifications.collect { (uuid, bytes) ->
                    when (uuid) {
                        Uuids.ANCS_NOTIFICATION_SOURCE -> onNotificationSource(bytes)
                        Uuids.ANCS_DATA_SOURCE -> assembler.feedAll(bytes).forEach { onResponse(it) }
                    }
                }
            },
        )
    }

    fun stop() {
        jobs.forEach { it.cancel() }
        if (active === this) active = null
    }

    /** Sends an iOS notification action; safe to call from any thread. */
    fun perform(key: String, positive: Boolean) {
        scope?.launch {
            val uid = mirror.uidFor(key) ?: return@launch
            writes.trySend(Write(performAction(uid, positive)))
        }
    }

    private fun onNotificationSource(bytes: ByteArray) {
        if (bytes.size < 8) return
        when (val request = mirror.onEvent(parseNotificationSource(bytes))) {
            is Request.FetchAttrs -> writes.trySend(Write(getNotificationAttributes(request.uid)))
            null -> Unit
        }
    }

    private fun onResponse(response: AncsResponse) {
        when (response) {
            is AncsResponse.NotificationAttrs -> {
                val appId = response.attrs[AncsAttr.APP_IDENTIFIER].orEmpty()
                val name = appNames[appId]
                if (name != null || appId.isEmpty()) {
                    mirror.onAttrs(response, name)
                } else {
                    val queue = waitingForName.getOrPut(appId) { mutableListOf() }
                    queue += response
                    if (queue.size == 1) {
                        // If iOS rejects the lookup, post with the bundle id rather than stalling this app.
                        writes.trySend(Write(getAppAttributes(appId)) { scope?.launch { flushWithoutName(appId) } })
                    }
                }
            }
            is AncsResponse.AppAttrs -> {
                val name = response.attrs[AncsAttr.APP_DISPLAY_NAME]?.takeIf { it.isNotEmpty() } ?: response.appId
                appNames[response.appId] = name
                onAppSeen(response.appId, name)
                waitingForName.remove(response.appId)?.forEach { mirror.onAttrs(it, name) }
            }
        }
    }

    private fun flushWithoutName(appId: String) {
        waitingForName.remove(appId)?.forEach { mirror.onAttrs(it, appId) }
    }

    private fun reset() {
        assembler.reset()
        waitingForName.clear()
        mirror.onDisconnect()
    }

    companion object {
        /** The running client, for notification action buttons. */
        @Volatile var active: AncsClient? = null
    }
}
