package dev.wristbridge.link

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.os.ParcelUuid
import android.content.Context
import android.os.BatteryManager
import android.util.Log
import dev.wristbridge.ble.Uuids
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Hosts the WristBridge service the iPhone app connects to, over the LE link that already exists for ANCS.
 * Caller must hold BLUETOOTH_CONNECT.
 */
@SuppressLint("MissingPermission")
class WatchGattServer(private val context: Context, private val scope: CoroutineScope) {
    private val _incoming = MutableSharedFlow<Frame>(extraBufferCapacity = Int.MAX_VALUE)
    val incoming: SharedFlow<Frame> = _incoming

    private val _phoneAppConnected = MutableStateFlow(false)
    val phoneAppConnected: StateFlow<Boolean> = _phoneAppConnected

    @Volatile var l2capPsm: Int = 0

    private var server: BluetoothGattServer? = null
    private lateinit var events: BluetoothGattCharacteristic
    @Volatile private var subscriber: BluetoothDevice? = null
    @Volatile private var mtu = 23
    private val assembler = FrameAssembler()
    private val prepared = mutableListOf<Pair<Int, ByteArray>>()
    private val notificationSent = Channel<Int>(Channel.CONFLATED)
    private val sendLock = Mutex()
    private var advertising = false
    private val advertiseCallback = object : AdvertiseCallback() {}

    private val callback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_DISCONNECTED && device == subscriber) unsubscribe()
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            this@WatchGattServer.mtu = mtu
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray,
        ) {
            val ok = characteristic.uuid == LinkUuids.CONTROL
            Log.d(TAG, "write ${value.size} B prepared=$preparedWrite offset=$offset ok=$ok")
            if (ok) {
                if (preparedWrite) {
                    // Long write: iOS sends pieces first and commits them with an execute request.
                    synchronized(prepared) { prepared.add(offset to value) }
                } else {
                    synchronized(assembler) { assembler.feed(value) }.forEach { _incoming.tryEmit(it) }
                }
            }
            if (responseNeeded) {
                // A Prepare Write Response must echo the value back, or iOS reports "invalid PDU".
                server?.sendResponse(
                    device, requestId,
                    if (ok) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_FAILURE,
                    offset, if (preparedWrite) value else null,
                )
            }
        }

        override fun onExecuteWrite(device: BluetoothDevice, requestId: Int, execute: Boolean) {
            val pieces = synchronized(prepared) { prepared.toList().also { prepared.clear() } }
            Log.d(TAG, "execute=$execute pieces=${pieces.size}")
            if (execute) {
                val whole = pieces.sortedBy { it.first }.fold(ByteArray(0)) { acc, (_, bytes) -> acc + bytes }
                synchronized(assembler) { assembler.feed(whole) }.forEach { _incoming.tryEmit(it) }
            }
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
        }

        override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic) {
            val value = if (characteristic.uuid == LinkUuids.L2CAP_PSM) byteArrayOf(l2capPsm.toByte(), (l2capPsm shr 8).toByte()) else ByteArray(0)
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, value.copyOfRange(minOf(offset, value.size), value.size))
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray,
        ) {
            if (descriptor.uuid == Uuids.CCCD && descriptor.characteristic.uuid == LinkUuids.EVENTS) {
                if (value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)) subscribe(device) else unsubscribe()
            }
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null)
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            notificationSent.trySend(status)
        }
    }

    fun start() {
        active = this
        val manager = context.getSystemService(BluetoothManager::class.java)
        val gattServer = manager.openGattServer(context, callback) ?: return
        events = BluetoothGattCharacteristic(
            LinkUuids.EVENTS, BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED,
        ).apply {
            addDescriptor(BluetoothGattDescriptor(Uuids.CCCD, BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED or BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED))
        }
        val service = BluetoothGattService(LinkUuids.SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
            addCharacteristic(BluetoothGattCharacteristic(LinkUuids.CONTROL, BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED))
            addCharacteristic(events)
            addCharacteristic(BluetoothGattCharacteristic(LinkUuids.L2CAP_PSM, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED))
        }
        gattServer.addService(service)
        server = gattServer
        setAdvertising(true)
    }

    fun stop() {
        if (active === this) active = null
        unsubscribe()
        setAdvertising(false)
        server?.close()
        server = null
    }

    /** Sends a frame as one or more notifications; false if the iPhone app isn't subscribed or a chunk failed. */
    suspend fun send(frame: Frame): Boolean = sendLock.withLock {
        val device = subscriber ?: return false
        val gattServer = server ?: return false
        // Once a frame has started, every chunk must go out or the iPhone's assembler desyncs; retry, never stop midway.
        var ok = true
        for (chunk in frame.chunks(mtu - 3)) {
            var sent = false
            repeat(3) { attempt ->
                if (sent) return@repeat
                while (notificationSent.tryReceive().isSuccess) { /* drop stale confirmations */ }
                if (gattServer.notifyCharacteristicChanged(device, events, false, chunk) == BluetoothStatusCodes.SUCCESS) {
                    val status = withTimeoutOrNull(2_000) { notificationSent.receive() }
                    sent = status == BluetoothGatt.GATT_SUCCESS || status == null // a missing confirmation still went out
                } else {
                    kotlinx.coroutines.delay(50L * (attempt + 1))
                }
            }
            if (!sent) {
                // Stop here rather than send the rest of a broken frame. Sending stays off until the iPhone
                // re-subscribes (it does when opened), which resets both sides. Never drop the link: ANCS and calls share it.
                Log.w(TAG, "notification failed mid-frame; waiting for the iPhone to re-subscribe")
                unsubscribe()
                ok = false
                break
            }
        }
        ok
    }

    /** Low-power advertising lets the iPhone app find this service; off while the app is connected. */
    private fun setAdvertising(on: Boolean) {
        val advertiser = context.getSystemService(BluetoothManager::class.java).adapter?.bluetoothLeAdvertiser ?: return
        if (on == advertising) return
        advertising = on
        if (on) {
            advertiser.startAdvertising(
                AdvertiseSettings.Builder()
                    .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_LOW)
                    .setConnectable(true)
                    .build(),
                AdvertiseData.Builder().addServiceUuid(ParcelUuid(LinkUuids.SERVICE)).setIncludeDeviceName(false).build(),
                advertiseCallback,
            )
        } else {
            advertiser.stopAdvertising(advertiseCallback)
        }
    }

    private fun subscribe(device: BluetoothDevice) {
        setAdvertising(false)
        subscriber = device
        synchronized(assembler) { assembler.reset() }
        _phoneAppConnected.value = true
        scope.launch {
            val battery = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            send(Frame.json(FrameType.HELLO, JSONObject().put("v", 1).put("battery", battery)))
        }
    }

    private fun unsubscribe() {
        subscriber = null
        _phoneAppConnected.value = false
        if (server != null) setAdvertising(true)
    }

    companion object {
        private const val TAG = "WatchGattServer"

        /** The running server, for diagnostics. */
        @Volatile var active: WatchGattServer? = null
    }
}
