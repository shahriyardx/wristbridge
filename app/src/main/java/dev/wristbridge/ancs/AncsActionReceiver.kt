package dev.wristbridge.ancs

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Sends a notification's iOS action (e.g. Clear, Decline) back to the iPhone. */
class AncsActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        val positive = intent.getBooleanExtra(EXTRA_POSITIVE, false)
        val client = AncsClient.active ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                client.perform(key, positive)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_KEY = "key"
        const val EXTRA_POSITIVE = "positive"
    }
}
