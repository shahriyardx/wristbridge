package dev.wristbridge.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SafeNameTest {
    @Test
    fun `plain names pass`() = assertEquals("photo.jpg", safeAppName("photo.jpg"))

    @Test
    fun `traversal and separators rejected`() {
        assertNull(safeAppName("../databases/health.db"))
        assertNull(safeAppName("a/b.txt"))
        assertNull(safeAppName(".."))
        assertNull(safeAppName(""))
    }
}
