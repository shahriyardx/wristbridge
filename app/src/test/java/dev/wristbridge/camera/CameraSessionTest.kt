package dev.wristbridge.camera

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraSessionTest {
    private var now = 0L
    private val session = CameraSession { now }

    @Test
    fun `open with no reply becomes Unreachable after 3 s`() {
        session.onOpenSent()
        now = 2_999
        session.tick()
        assertEquals(CameraState.Waiting, session.state.value)
        now = 3_001
        session.tick()
        assertEquals(CameraState.Unreachable, session.state.value)
    }

    @Test
    fun `failed send is Unreachable at once`() {
        session.onOpenFailed()
        assertEquals(CameraState.Unreachable, session.state.value)
    }

    @Test
    fun `state reply makes Ready`() {
        session.onOpenSent()
        session.onState(JSONObject().put("ready", true).put("front", true).put("timer", false))
        assertEquals(CameraState.Ready(front = true, timer = false), session.state.value)
    }

    @Test
    fun `reply after Unreachable recovers`() {
        session.onOpenSent()
        now = 5_000
        session.tick()
        session.onState(JSONObject().put("ready", true).put("front", false).put("timer", true))
        assertEquals(CameraState.Ready(front = false, timer = true), session.state.value)
    }

    @Test
    fun `not ready reply means iPhone camera closed`() {
        session.onOpenSent()
        session.onState(JSONObject().put("ready", false).put("front", false).put("timer", false))
        assertEquals(CameraState.Unreachable, session.state.value)
    }
}
