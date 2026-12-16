package dev.wristbridge.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

sealed interface CameraState {
    data object Idle : CameraState
    data object Waiting : CameraState
    data class Ready(val front: Boolean, val timer: Boolean) : CameraState
    /** The iPhone app isn't open on the Camera tab (or isn't reachable at all). */
    data object Unreachable : CameraState
}

/** What the watch camera screen shows, driven by replies from the iPhone. */
class CameraSession(private val now: () -> Long = System::currentTimeMillis) {
    private val _state = MutableStateFlow<CameraState>(CameraState.Idle)
    val state: StateFlow<CameraState> = _state
    private var waitingSince = 0L

    fun onOpenSent() {
        waitingSince = now()
        _state.value = CameraState.Waiting
    }

    fun onOpenFailed() {
        _state.value = CameraState.Unreachable
    }

    fun onState(json: JSONObject) {
        _state.value = if (json.optBoolean("ready")) {
            CameraState.Ready(front = json.optBoolean("front"), timer = json.optBoolean("timer"))
        } else {
            CameraState.Unreachable
        }
    }

    fun tick() {
        if (_state.value == CameraState.Waiting && now() - waitingSince > TIMEOUT_MS) _state.value = CameraState.Unreachable
    }

    fun close() {
        _state.value = CameraState.Idle
    }

    private companion object {
        const val TIMEOUT_MS = 3_000L
    }
}
