package dev.wristbridge.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import dev.wristbridge.R
import dev.wristbridge.ams.AmsClient
import dev.wristbridge.ams.MediaSessionMirror
import dev.wristbridge.ancs.AncsClient
import dev.wristbridge.ancs.AndroidPoster
import dev.wristbridge.ancs.NotificationMirror
import dev.wristbridge.ble.LinkState
import dev.wristbridge.ble.PhoneLink
import dev.wristbridge.pairing.bondedIphone
import dev.wristbridge.pbap.ContactsRepository
import dev.wristbridge.settings.SettingsStore
import dev.wristbridge.tile.NowPlayingTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps the LE link to the iPhone alive and runs the bridges over it. */
class BridgeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var link: PhoneLink? = null
    private var ancs: AncsClient? = null
    private var ams: AmsClient? = null
    private var media: MediaSessionMirror? = null
    @Volatile private var muted = emptySet<String>()
    @Volatile private var vibrate = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Connection", NotificationManager.IMPORTANCE_MIN),
        )
        ServiceCompat.startForeground(this, ONGOING_ID, ongoing("Connecting to iPhone"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)

        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return
        }
        val iphone = getSystemService(BluetoothManager::class.java).adapter?.bondedIphone()
        if (iphone == null) {
            stopSelf()
            return
        }
        BridgeState.mutablePhoneName.value = iphone.name
        BridgeState.mutablePhoneAddress.value = iphone.address

        val link = PhoneLink(this).also { link = it }
        val settings = SettingsStore(this)
        scope.launch { settings.mutedApps.collect { muted = it } }
        scope.launch { settings.vibrate.collect { vibrate = it } }
        val mirror = NotificationMirror(AndroidPoster(this) { vibrate }) { muted }
        ancs = AncsClient(link, mirror) { appId, name -> scope.launch { settings.addSeenApp(appId, name) } }
            .also { it.start(scope) }
        val ams = AmsClient(link).also { this.ams = it; it.start(scope) }
        val media = MediaSessionMirror(this, ams).also { this.media = it }
        scope.launch {
            ams.nowPlaying.collect {
                BridgeState.mutableNowPlaying.value = it
                media.update(it)
            }
        }
        scope.launch {
            ams.nowPlaying.map { Triple(it.title, it.artist, it.isPlaying) }.distinctUntilChanged().collect {
                NowPlayingTileService.requestUpdate(this@BridgeService)
            }
        }
        scope.launch {
            link.state.collect { state ->
                BridgeState.mutableLink.value = state
                val text = if (state is LinkState.Connected) "Connected to ${iphone.name ?: "iPhone"}" else "Reconnecting to iPhone"
                getSystemService(NotificationManager::class.java).notify(ONGOING_ID, ongoing(text))
            }
        }
        scope.launch {
            // Contacts change rarely: refresh once per service start, after the iPhone is reachable.
            link.state.first { it is LinkState.Connected }
            ContactsRepository.get(this@BridgeService).refresh(iphone.address)
        }
        link.connect(iphone.address)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        ancs?.stop()
        ams?.stop()
        media?.release()
        link?.close()
        scope.cancel()
        BridgeState.mutableLink.value = LinkState.Disconnected
        super.onDestroy()
    }

    private fun ongoing(text: String) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("WristBridge")
        .setContentText(text)
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .build()

    companion object {
        private const val CHANNEL = "bridge_status"
        private const val ONGOING_ID = 1000

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, BridgeService::class.java))
            } catch (e: IllegalStateException) {
                // Background start not allowed right now; the next app launch or boot retries.
                Log.w("BridgeService", "start refused", e)
            }
        }
    }
}
