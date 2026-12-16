package dev.wristbridge.settings

import dev.wristbridge.link.Frame
import dev.wristbridge.link.FrameType
import dev.wristbridge.link.WatchGattServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

val ACCENTS = setOf("blurple", "lavender", "peach", "mint")
val HEALTH_INTERVALS = setOf(15, 30, 60)

data class WatchSettings(val vibrate: Boolean, val muted: Set<String>, val apps: Map<String, String>, val healthIntervalMin: Int, val accent: String)

data class SettingsUpdate(val vibrate: Boolean? = null, val muted: Set<String>? = null, val healthIntervalMin: Int? = null, val accent: String? = null)

fun settingsJson(s: WatchSettings): JSONObject = JSONObject()
    .put("vibrate", s.vibrate)
    .put("muted", JSONArray(s.muted.sorted()))
    .put("apps", JSONObject(s.apps))
    .put("healthIntervalMin", s.healthIntervalMin)
    .put("accent", s.accent)

/** Only keys that are present and valid; anything else is ignored rather than stored. */
fun parseSettingsSet(json: JSONObject) = SettingsUpdate(
    vibrate = if (json.has("vibrate")) json.optBoolean("vibrate") else null,
    muted = json.optJSONArray("muted")?.let { arr -> (0 until arr.length()).map { arr.getString(it) }.toSet() },
    healthIntervalMin = json.optInt("healthIntervalMin", -1).takeIf { it in HEALTH_INTERVALS },
    accent = json.optString("accent").takeIf { it in ACCENTS },
)

/** Lets the iPhone app read and change the watch's settings. */
class SettingsSyncHandler(private val store: SettingsStore, private val gatt: WatchGattServer) {
    fun start(scope: CoroutineScope) {
        scope.launch {
            gatt.incoming.collect { frame ->
                when (frame.type) {
                    FrameType.SETTINGS_GET -> send()
                    FrameType.SETTINGS_SET -> {
                        // A malformed payload is ignored rather than crashing the bridge.
                        runCatching { frame.json() }.getOrNull()?.let { store.apply(parseSettingsSet(it)) }
                        send()
                    }
                }
            }
        }
    }

    private suspend fun send() {
        val current = combine(store.vibrate, store.mutedApps, store.seenApps, store.healthIntervalMin, store.accent) { v, m, a, i, c ->
            WatchSettings(v, m, a, i, c)
        }.first()
        gatt.send(Frame.json(FrameType.SETTINGS, settingsJson(current)))
    }
}
