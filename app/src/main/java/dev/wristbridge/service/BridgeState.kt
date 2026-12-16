package dev.wristbridge.service

import dev.wristbridge.ams.NowPlaying
import dev.wristbridge.ble.LinkState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the UI reads; written only by [BridgeService]. */
object BridgeState {
    internal val mutableLink = MutableStateFlow<LinkState>(LinkState.Disconnected)
    val link: StateFlow<LinkState> = mutableLink

    internal val mutablePhoneName = MutableStateFlow<String?>(null)
    val phoneName: StateFlow<String?> = mutablePhoneName

    internal val mutablePhoneAddress = MutableStateFlow<String?>(null)
    val phoneAddress: StateFlow<String?> = mutablePhoneAddress

    internal val mutableNowPlaying = MutableStateFlow(NowPlaying.EMPTY)
    val nowPlaying: StateFlow<NowPlaying> = mutableNowPlaying

    internal val mutablePhoneAppConnected = MutableStateFlow(false)
    /** True while the WristBridge iPhone app is subscribed to the watch's service. */
    val phoneAppConnected: StateFlow<Boolean> = mutablePhoneAppConnected

    internal val mutableHealthPaused = MutableStateFlow(false)
    /** True after 24 h without the iPhone app confirming a health sync. */
    val healthPaused: StateFlow<Boolean> = mutableHealthPaused

    internal val mutablePhoneBattery = MutableStateFlow<Pair<Int, Boolean>?>(null)
    /** iPhone battery percent and charging flag, from the iPhone app. */
    val phoneBattery: StateFlow<Pair<Int, Boolean>?> = mutablePhoneBattery
}
