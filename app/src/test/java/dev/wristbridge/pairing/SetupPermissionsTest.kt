package dev.wristbridge.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetupPermissionsTest {
    @Test
    fun `wear os 6 uses the new health permissions`() {
        assertEquals(
            listOf("android.permission.ACTIVITY_RECOGNITION", "android.permission.health.READ_HEART_RATE"),
            SetupPermissions.foreground(36).toList(),
        )
        assertEquals("android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND", SetupPermissions.background(36))
    }

    @Test
    fun `wear os 4 and 5 use body sensors`() {
        assertEquals(
            listOf("android.permission.ACTIVITY_RECOGNITION", "android.permission.BODY_SENSORS"),
            SetupPermissions.foreground(34).toList(),
        )
        assertEquals("android.permission.BODY_SENSORS_BACKGROUND", SetupPermissions.background(34))
    }

    @Test
    fun `background is asked after foreground and setup ends when all granted`() {
        val fg = SetupPermissions.foreground(36)
        assertEquals(fg.toList(), SetupPermissions.nextStep(36) { false }?.toList())
        assertEquals(listOf(SetupPermissions.background(36)), SetupPermissions.nextStep(36) { it in fg }?.toList())
        assertNull(SetupPermissions.nextStep(36) { true })
    }

    @Test
    fun `photo access is not part of health setup`() {
        assertEquals(false, SetupPermissions.foreground(36).any { it.contains("READ_MEDIA") })
    }
}
