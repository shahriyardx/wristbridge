package dev.wristbridge.pairing

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import dev.wristbridge.ble.Uuids
import java.util.UUID

data class BondedDeviceInfo(val address: String, val name: String?, val uuids: List<String>)

fun pickIphone(bonded: List<BondedDeviceInfo>): BondedDeviceInfo? = bonded.firstOrNull { device ->
    val ids = device.uuids.mapNotNull { runCatching { UUID.fromString(it) }.getOrNull() }
    Uuids.HANDSFREE_AG in ids && Uuids.APPLE_DEVICE in ids
}

/** Caller must hold BLUETOOTH_CONNECT. */
@SuppressLint("MissingPermission")
fun BluetoothAdapter.bondedIphone(): BondedDeviceInfo? = pickIphone(
    bondedDevices.map { d ->
        BondedDeviceInfo(d.address, d.name, d.uuids.orEmpty().map { it.uuid.toString() })
    },
)
