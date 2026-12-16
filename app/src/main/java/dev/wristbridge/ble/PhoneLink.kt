package dev.wristbridge.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import java.util.UUID
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface LinkState {
    data object Disconnected : LinkState
    data object Connecting : LinkState
    data class Connected(val services: List<UUID>) : LinkState
}

/** One LE GATT connection to the bonded iPhone. Caller must hold BLUETOOTH_CONNECT. */
@SuppressLint("MissingPermission")
class PhoneLink(private val context: Context) {
    private val _state = MutableStateFlow<LinkState>(LinkState.Disconnected)
    val state: StateFlow<LinkState> = _state

    // Unbounded: a dropped ANCS Data Source chunk would desync the assembler.
    private val _notifications = MutableSharedFlow<Pair<UUID, ByteArray>>(extraBufferCapacity = Int.MAX_VALUE)
    val notifications: SharedFlow<Pair<UUID, ByteArray>> = _notifications

    @Volatile private var gatt: BluetoothGatt? = null
    private val queue = GattQueue { op -> gatt?.let { start(it, op) } ?: false }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> g.requestMtu(512)
                BluetoothProfile.STATE_DISCONNECTED -> {
                    queue.clear()
                    g.close()
                    if (gatt === g) gatt = null
                    // Direct connect failed or the link dropped: wait in the background until the iPhone is back.
                    address?.let { open(it, autoConnect = true) }
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            g.discoverServices()
        }

        override fun onServiceChanged(g: BluetoothGatt) {
            g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            _state.value = LinkState.Connected(g.services.map { it.uuid })
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            queue.onComplete(status)
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            queue.onComplete(status)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            queue.onComplete(status)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            _notifications.tryEmit(c.uuid to value)
        }
    }

    @Volatile private var address: String? = null

    /** Connects directly first (fast when the iPhone is near), then falls back to background autoConnect. */
    fun connect(address: String) {
        close()
        this.address = address
        open(address, autoConnect = false)
    }

    fun close() {
        address = null
        queue.clear()
        gatt?.close()
        gatt = null
        _state.value = LinkState.Disconnected
    }

    private fun open(address: String, autoConnect: Boolean) {
        val adapter = context.getSystemService(BluetoothManager::class.java).adapter
        if (adapter?.isEnabled != true) {
            _state.value = LinkState.Disconnected // the service reconnects when Bluetooth comes back on
            return
        }
        val device = adapter.getRemoteDevice(address)
        _state.value = LinkState.Connecting
        @Suppress("DEPRECATION") // the non-deprecated overload needs API 37; minSdk is 33
        gatt = device.connectGatt(context, autoConnect, callback, BluetoothDevice.TRANSPORT_LE)
    }

    /** Returns the GATT status (0 = success) or a [GattQueue] error code. */
    suspend fun write(charUuid: UUID, bytes: ByteArray, withResponse: Boolean = true): Int =
        queue.submit(GattOp.WriteChar(charUuid, bytes, withResponse))

    suspend fun enableNotifications(charUuid: UUID): Int = queue.submit(GattOp.EnableNotify(charUuid))

    private fun characteristic(g: BluetoothGatt, uuid: UUID): BluetoothGattCharacteristic? =
        g.services.firstNotNullOfOrNull { it.getCharacteristic(uuid) }

    private fun start(g: BluetoothGatt, op: GattOp): Boolean = when (op) {
        is GattOp.WriteChar -> characteristic(g, op.uuid)?.let {
            val type = if (op.withResponse) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            g.writeCharacteristic(it, op.bytes, type) == BluetoothStatusCodes.SUCCESS
        } ?: false
        is GattOp.EnableNotify -> characteristic(g, op.charUuid)?.let {
            g.setCharacteristicNotification(it, true) &&
                g.writeDescriptor(it.getDescriptor(Uuids.CCCD), BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                BluetoothStatusCodes.SUCCESS
        } ?: false
        is GattOp.Read -> characteristic(g, op.uuid)?.let { g.readCharacteristic(it) } ?: false
    }
}
