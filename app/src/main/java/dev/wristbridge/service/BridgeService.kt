package dev.wristbridge.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import dev.wristbridge.pairing.BondedDeviceInfo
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
import dev.wristbridge.extras.FindWatch
import dev.wristbridge.files.FileProvider
import dev.wristbridge.link.FrameType
import dev.wristbridge.files.FilesHandler
import dev.wristbridge.health.HealthStore
import dev.wristbridge.health.HealthSyncHandler
import dev.wristbridge.health.PassiveCollector
import dev.wristbridge.link.L2capServer
import dev.wristbridge.link.WatchGattServer
import dev.wristbridge.pairing.bondedIphone
import dev.wristbridge.pbap.ContactsRepository
import dev.wristbridge.settings.SettingsStore
import dev.wristbridge.settings.SettingsSyncHandler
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
    // One thread for all bridge state: the mirror, assembler and caches are not thread-safe.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private var link: PhoneLink? = null
    private var ancs: AncsClient? = null
    private var ams: AmsClient? = null
    private var media: MediaSessionMirror? = null
    private var gattServer: WatchGattServer? = null
    private var bulk: L2capServer? = null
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
                val text = if (state is LinkState.Connected) "Connected to ${BridgeState.phoneName.value ?: "iPhone"}" else "Reconnecting to iPhone"
                getSystemService(NotificationManager::class.java).notify(ONGOING_ID, ongoing(text))
            }
        }
        scope.launch {
            // Contacts change rarely: refresh once per service start, after the iPhone is reachable.
            link.state.first { it is LinkState.Connected }
            BridgeState.phoneAddress.value?.let { ContactsRepository.get(this@BridgeService).refresh(it) }
        }
        scope.launch { PassiveCollector.register(this@BridgeService) }
        val gattServer = WatchGattServer(this, scope).also { this.gattServer = it; it.start() }
        val bulk = L2capServer(this, scope).also { this.bulk = it }
        gattServer.l2capPsm = bulk.start()
        FilesHandler(FileProvider(this), gattServer, bulk, scope).start()
        scope.launch {
            gattServer.incoming.collect { frame ->
                when (frame.type) {
                    FrameType.FIND_WATCH -> if (frame.json().optBoolean("on")) FindWatch.start(this@BridgeService) else FindWatch.stop(this@BridgeService)
                    FrameType.PHONE_BATTERY -> frame.json().let {
                        BridgeState.mutablePhoneBattery.value = it.optInt("level") to it.optBoolean("charging")
                    }
                }
            }
        }
        scope.launch { gattServer.phoneAppConnected.collect { BridgeState.mutablePhoneAppConnected.value = it } }
        val healthSync = HealthSyncHandler(HealthStore.get(this), gattServer, settings.healthIntervalMin).also { it.start(scope) }
        SettingsSyncHandler(settings, gattServer).start(scope)
        scope.launch { healthSync.paused.collect { BridgeState.mutableHealthPaused.value = it } }
        ContextCompat.registerReceiver(
            this, bluetoothOn, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        connectToIphone(iphone)
    }

    /** Bluetooth off kills every GATT client; reconnect once the adapter is back on. */
    private val bluetoothOn = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON) {
                // Bluetooth off kills the GATT server, advertising and the L2CAP socket too.
                gattServer?.let { server ->
                    server.stop()
                    server.start()
                    bulk?.let { b -> b.stop(); server.l2capPsm = b.start() }
                }
                reconnect()
            }
        }
    }

    /** Re-run by every start request (app launch, boot, ACL connect): recovers a dead link or a newly paired iPhone. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        reconnect()
        return START_STICKY
    }

    private fun reconnect() {
        val link = link ?: return
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        val iphone = getSystemService(BluetoothManager::class.java).adapter?.bondedIphone() ?: return
        if (link.state.value is LinkState.Connected && iphone.address == BridgeState.phoneAddress.value) return
        connectToIphone(iphone)
    }

    private fun connectToIphone(iphone: BondedDeviceInfo) {
        BridgeState.mutablePhoneName.value = iphone.name
        BridgeState.mutablePhoneAddress.value = iphone.address
        link?.connect(iphone.address)
    }

    override fun onDestroy() {
        if (link != null) unregisterReceiver(bluetoothOn)
        gattServer?.stop()
        bulk?.stop()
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
            // A connectedDevice foreground service without BLUETOOTH_CONNECT throws on API 34+ (e.g. boot before onboarding).
            if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
            try {
                context.startForegroundService(Intent(context, BridgeService::class.java))
            } catch (e: IllegalStateException) {
                // Background start not allowed right now; the next app launch or boot retries.
                Log.w("BridgeService", "start refused", e)
            }
        }
    }
}
