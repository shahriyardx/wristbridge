package dev.wristbridge.health

import dev.wristbridge.link.Frame
import dev.wristbridge.link.FrameType
import dev.wristbridge.link.WatchGattServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

fun batchJson(samples: List<HealthSample>, last: Long, store: String): JSONObject = JSONObject()
    .put("last", last)
    .put("store", store)
    .put(
        "samples",
        JSONArray(samples.map { JSONObject().put("id", it.id).put("type", it.type).put("start", it.start).put("end", it.end).put("value", it.value) }),
    )

/** Serves health batches to the iPhone app and tells it when new data exists. */
class HealthSyncHandler(
    private val store: HealthStore,
    private val server: WatchGattServer,
    private val intervalMin: kotlinx.coroutines.flow.Flow<Int> = kotlinx.coroutines.flow.flowOf(15),
) {
    private val batcher = HealthBatcher(store)
    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused

    fun start(scope: CoroutineScope) {
        scope.launch {
            server.incoming.collect { frame ->
                when (frame.type) {
                    FrameType.HEALTH_REQUEST -> {
                        val req = runCatching { frame.json() }.getOrNull() ?: return@collect
                        val (samples, last) = batcher.batch(req.optLong("after"), req.optInt("max", 50).coerceIn(1, 200))
                        server.send(Frame.json(FrameType.HEALTH_BATCH, batchJson(samples, last, store.storeId)))
                    }
                    FrameType.HEALTH_ACK -> {
                        val ack = runCatching { frame.json() }.getOrNull() ?: return@collect
                        batcher.ack(ack.optLong("upTo"))
                        batcher.prune(System.currentTimeMillis())
                        refreshPaused()
                    }
                }
            }
        }
        scope.launch {
            // While the iPhone app is connected, announce new data now and every 15 minutes.
            // A new interval from the iPhone restarts the loop at once instead of after the current wait.
            kotlinx.coroutines.flow.combine(server.phoneAppConnected, intervalMin) { c, i -> c to i }.collectLatest { (connected, minutes) ->
                while (connected) {
                    server.send(Frame.json(FrameType.HEALTH_AVAILABLE, JSONObject().put("upTo", store.latestId())))
                    delay(minutes * 60_000L)
                }
            }
        }
        scope.launch {
            while (true) {
                refreshPaused()
                delay(ANNOUNCE_EVERY_MS)
            }
        }
    }

    private fun refreshPaused() {
        _paused.value = syncPaused(store.lastAckAt(), System.currentTimeMillis())
    }

    private companion object {
        const val ANNOUNCE_EVERY_MS = 15 * 60_000L
    }
}
