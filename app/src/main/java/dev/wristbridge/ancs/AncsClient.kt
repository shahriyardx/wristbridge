package dev.wristbridge.ancs

import dev.wristbridge.ble.LinkState
import dev.wristbridge.ble.PhoneLink
import dev.wristbridge.ble.Uuids
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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

    fun start(scope: CoroutineScope) {
        active = this
        jobs = listOf(
            scope.launch {
                link.state.collect { state ->
                    if (state is LinkState.Connected && Uuids.ANCS_SERVICE in state.services) {
                        // Apple: subscribe to Data Source before Notification Source.
                        link.enableNotifications(Uuids.ANCS_DATA_SOURCE)
                        link.enableNotifications(Uuids.ANCS_NOTIFICATION_SOURCE)
                    } else {
                        reset()
                    }
                }
            },
            scope.launch {
                link.notifications.collect { (uuid, bytes) ->
                    when (uuid) {
                        Uuids.ANCS_NOTIFICATION_SOURCE -> onNotificationSource(bytes)
                        Uuids.ANCS_DATA_SOURCE -> assembler.feed(bytes)?.let { onResponse(it) }
                    }
                }
            },
        )
    }

    fun stop() {
        jobs.forEach { it.cancel() }
        if (active === this) active = null
    }

    suspend fun perform(key: String, positive: Boolean) {
        val uid = mirror.uidFor(key) ?: return
        link.write(Uuids.ANCS_CONTROL_POINT, performAction(uid, positive))
    }

    private suspend fun onNotificationSource(bytes: ByteArray) {
        if (bytes.size < 8) return
        when (val request = mirror.onEvent(parseNotificationSource(bytes))) {
            is Request.FetchAttrs -> link.write(Uuids.ANCS_CONTROL_POINT, getNotificationAttributes(request.uid))
            null -> Unit
        }
    }

    private suspend fun onResponse(response: AncsResponse) {
        when (response) {
            is AncsResponse.NotificationAttrs -> {
                val appId = response.attrs[AncsAttr.APP_IDENTIFIER].orEmpty()
                val name = appNames[appId]
                if (name != null || appId.isEmpty()) {
                    mirror.onAttrs(response, name)
                } else {
                    val queue = waitingForName.getOrPut(appId) { mutableListOf() }
                    queue += response
                    if (queue.size == 1) link.write(Uuids.ANCS_CONTROL_POINT, getAppAttributes(appId))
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
