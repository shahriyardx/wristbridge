package dev.wristbridge.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.wristbridge.health.passiveDataTypes
import dev.wristbridge.link.Frame
import dev.wristbridge.link.FrameType
import dev.wristbridge.link.WatchGattServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Debug-only hooks for device checks driven from adb. */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    "ping" -> {
                        val ok = WatchGattServer.active?.send(Frame.json(FrameType.HEALTH_AVAILABLE, JSONObject().put("upTo", 0))) == true
                        Log.i(TAG, "ping sent=$ok")
                    }
                    "health" -> Log.i(TAG, "passive types: ${passiveDataTypes(context)}")
                }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "WristBridgeDebug"
    }
}
