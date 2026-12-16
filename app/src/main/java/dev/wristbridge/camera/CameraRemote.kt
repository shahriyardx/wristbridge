package dev.wristbridge.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.wristbridge.link.Frame
import dev.wristbridge.link.FrameType
import dev.wristbridge.link.L2capServer
import dev.wristbridge.link.WatchGattServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Drives the iPhone camera from the watch: commands over GATT, preview frames over the bulk channel. */
class CameraRemote(private val gatt: WatchGattServer, private val bulk: L2capServer, private val scope: CoroutineScope) {
    val session = CameraSession()
    private val _preview = MutableStateFlow<Bitmap?>(null)
    val preview: StateFlow<Bitmap?> = _preview
    private val _shots = MutableStateFlow(0)
    /** Increments on each saved photo, so the screen can flash a confirmation. */
    val shots: StateFlow<Int> = _shots

    fun start() {
        active = this
        scope.launch {
            gatt.incoming.collect { frame ->
                when (frame.type) {
                    FrameType.CAMERA_STATE -> session.onState(frame.json())
                    FrameType.CAMERA_SHOT -> if (frame.json().optBoolean("ok")) _shots.value++
                }
            }
        }
        scope.launch {
            bulk.frames.collect { frame ->
                if (frame.type == FrameType.PREVIEW_JPEG) _preview.value = BitmapFactory.decodeByteArray(frame.payload, 0, frame.payload.size)
            }
        }
    }

    fun open() = scope.launch {
        _preview.value = null
        if (command("open")) session.onOpenSent() else session.onOpenFailed()
    }

    fun close() = scope.launch {
        command("close")
        session.close()
        _preview.value = null
    }

    fun shutter() = scope.launch { command("shutter") }
    fun flip() = scope.launch { command("flip") }
    fun toggleTimer() = scope.launch { command("timer") }
    fun tick() = session.tick()

    private suspend fun command(cmd: String) = gatt.send(Frame.json(FrameType.CAMERA_CMD, JSONObject().put("cmd", cmd)))

    companion object {
        @Volatile var active: CameraRemote? = null
    }
}
