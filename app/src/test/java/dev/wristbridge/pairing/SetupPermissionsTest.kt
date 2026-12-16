package dev.wristbridge.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupPermissionsTest {
    @Test
    fun `nothing granted needs foreground first`() {
        val step = SetupPermissions.nextStep { false }
        assertEquals(SetupPermissions.FOREGROUND.toList(), step?.toList())
    }

    @Test
    fun `background health comes after foreground`() {
        val step = SetupPermissions.nextStep { it in SetupPermissions.FOREGROUND }
        assertEquals(listOf(SetupPermissions.BACKGROUND_HEALTH), step?.toList())
    }

    @Test
    fun `all granted means setup is done`() {
        assertTrue(SetupPermissions.nextStep { true } == null)
    }
}
