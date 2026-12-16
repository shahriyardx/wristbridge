package dev.wristbridge.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starts the bridge after boot and whenever a Bluetooth device (the iPhone) connects. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        BridgeService.start(context)
    }
}
