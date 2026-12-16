package dev.wristbridge.service

import dev.wristbridge.ble.LinkState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the UI reads; written only by [BridgeService]. */
object BridgeState {
    internal val mutableLink = MutableStateFlow<LinkState>(LinkState.Disconnected)
    val link: StateFlow<LinkState> = mutableLink

    internal val mutablePhoneName = MutableStateFlow<String?>(null)
    val phoneName: StateFlow<String?> = mutablePhoneName
}
