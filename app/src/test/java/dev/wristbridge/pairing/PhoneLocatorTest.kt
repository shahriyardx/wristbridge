package dev.wristbridge.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneLocatorTest {
    private val headset = BondedDeviceInfo(
        address = "AA:AA:AA:AA:AA:01",
        name = "Buds",
        uuids = listOf("0000110b-0000-1000-8000-00805f9b34fb"),
    )
    private val iphone = BondedDeviceInfo(
        address = "AA:AA:AA:AA:33:7F",
        name = "iPhone",
        uuids = listOf(
            "00000000-deca-fade-deca-deafdecacafe",
            "0000111f-0000-1000-8000-00805f9b34fb",
            "0000112f-0000-1000-8000-00805f9b34fb",
        ),
    )

    @Test
    fun `pickIphone returns device advertising Handsfree_AG and Apple UUID`() {
        assertEquals(iphone, pickIphone(listOf(headset, iphone)))
    }

    @Test
    fun `pickIphone returns null for empty list`() {
        assertNull(pickIphone(emptyList()))
    }

    @Test
    fun `pickIphone ignores Android phone with Handsfree_AG but no Apple UUID`() {
        val android = iphone.copy(name = "Pixel", uuids = listOf("0000111f-0000-1000-8000-00805f9b34fb"))
        assertNull(pickIphone(listOf(android)))
    }
}
