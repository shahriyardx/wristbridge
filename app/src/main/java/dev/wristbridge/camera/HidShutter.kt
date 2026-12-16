package dev.wristbridge.camera

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A one-button consumer-control HID: "Volume Up", which the iPhone Camera app uses as its shutter. */
object ShutterReports {
    const val REPORT_ID = 1
    val PRESS = byteArrayOf(0x01)
    val RELEASE = byteArrayOf(0x00)
    val DESCRIPTOR = byteArrayOf(
        0x05, 0x0C, // Usage Page (Consumer)
        0x09, 0x01, // Usage (Consumer Control)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), REPORT_ID.toByte(), //   Report ID
        0x15, 0x00, 0x25, 0x01, //   Logical 0..1
        0x75, 0x01, 0x95.toByte(), 0x01, //   1 bit
        0x09, 0xE9.toByte(), //   Usage (Volume Increment)
        0x81.toByte(), 0x02, //   Input (Data, Var, Abs)
        0x75, 0x07, 0x95.toByte(), 0x01, 0x81.toByte(), 0x03, //   7 bits padding
        0xC0.toByte(), // End Collection
    )
}

enum class ShutterState { Off, Connecting, Ready, Unavailable }

/**
 * Connects to the iPhone as a Bluetooth shutter remote only while the camera screen is open, so iOS
 * doesn't treat the watch as a keyboard the rest of the time. Caller must hold BLUETOOTH_CONNECT.
 */
@SuppressLint("MissingPermission")
class HidShutter(private val context: Context) {
    private val _state = MutableStateFlow(ShutterState.Off)
    val state: StateFlow<ShutterState> = _state

    // Callbacks are tiny; the main executor avoids leaking a thread per screen visit.
    private val executor = context.mainExecutor
    private var hid: BluetoothHidDevice? = null
    private var target: BluetoothDevice? = null
    @Volatile private var connected: BluetoothDevice? = null
    @Volatile private var closed = false
    /** Bumped on every open(); a profile proxy from an older open is closed instead of used. */
    @Volatile private var generation = 0

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            if (registered) target?.let { hid?.connect(it) } else if (_state.value != ShutterState.Off) _state.value = ShutterState.Unavailable
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> { connected = device; _state.value = ShutterState.Ready }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    connected = null
                    if (_state.value != ShutterState.Off) _state.value = ShutterState.Unavailable
                }
            }
        }
    }

    fun open(iphoneAddress: String) {
        val adapter: BluetoothAdapter = context.getSystemService(BluetoothManager::class.java).adapter ?: run {
            _state.value = ShutterState.Unavailable
            return
        }
        closed = false
        val mine = ++generation
        target = adapter.getRemoteDevice(iphoneAddress)
        _state.value = ShutterState.Connecting
        val ok = adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                val device = proxy as BluetoothHidDevice
                if (closed || mine != generation) {
                    // The screen was left before the proxy arrived: don't register a keyboard nobody will close.
                    adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, device)
                    return
                }
                hid = device
                val sdp = BluetoothHidDeviceAppSdpSettings(
                    "WristBridge Shutter", "Camera shutter", "WristBridge", BluetoothHidDevice.SUBCLASS1_NONE, ShutterReports.DESCRIPTOR,
                )
                if (!device.registerApp(sdp, null, null, executor, callback)) _state.value = ShutterState.Unavailable
            }

            override fun onServiceDisconnected(profile: Int) {
                hid = null
                if (_state.value != ShutterState.Off) _state.value = ShutterState.Unavailable
            }
        }, BluetoothProfile.HID_DEVICE)
        if (!ok) _state.value = ShutterState.Unavailable
    }

    /** Presses and releases Volume Up; false if not connected. */
    suspend fun press(): Boolean {
        val device = connected ?: return false
        val h = hid ?: return false
        if (!h.sendReport(device, ShutterReports.REPORT_ID, ShutterReports.PRESS)) return false
        delay(60)
        return h.sendReport(device, ShutterReports.REPORT_ID, ShutterReports.RELEASE)
    }

    /** Gives up on a connection attempt that never completed. */
    fun markUnavailable() {
        if (_state.value == ShutterState.Connecting) _state.value = ShutterState.Unavailable
    }

    fun close() {
        closed = true
        _state.value = ShutterState.Off
        val h = hid ?: return
        connected?.let { runCatching { h.disconnect(it) } }
        runCatching { h.unregisterApp() }
        context.getSystemService(BluetoothManager::class.java).adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, h)
        hid = null
        connected = null
    }

}
