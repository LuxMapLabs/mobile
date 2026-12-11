package com.luxmap.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {
    @Test
    fun `system follows the phone setting`() {
        assertTrue(ThemeMode.SYSTEM.useDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.useDark(systemDark = false))
    }

    @Test
    fun `light and dark ignore the phone setting`() {
        assertFalse(ThemeMode.LIGHT.useDark(systemDark = true))
        assertTrue(ThemeMode.DARK.useDark(systemDark = false))
    }

    @Test
    fun `stored values map back and unknown values fall back to system`() {
        ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromStored(it.stored)) }
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored("sepia"))
    }
}
