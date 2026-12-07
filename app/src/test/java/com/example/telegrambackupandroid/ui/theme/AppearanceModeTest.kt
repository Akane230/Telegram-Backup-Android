package com.example.telegrambackupandroid.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceModeTest {
    @Test
    fun missingAndUnrecognizedValuesDefaultToSystem() {
        assertEquals(AppearanceMode.SYSTEM, AppearanceMode.fromStored(null))
        assertEquals(AppearanceMode.SYSTEM, AppearanceMode.fromStored("future-mode"))
        assertEquals(AppearanceMode.SYSTEM, AppearanceMode.fromStored("system"))
        assertEquals(AppearanceMode.LIGHT, AppearanceMode.fromStored("light"))
        assertEquals(AppearanceMode.DARK, AppearanceMode.fromStored("dark"))
    }

    @Test
    fun onlySystemModeFollowsAndroidAppearance() {
        assertFalse(AppearanceMode.SYSTEM.useDarkTheme(false))
        assertTrue(AppearanceMode.SYSTEM.useDarkTheme(true))
        for (systemDark in listOf(false, true)) {
            assertFalse(AppearanceMode.LIGHT.useDarkTheme(systemDark))
            assertTrue(AppearanceMode.DARK.useDarkTheme(systemDark))
        }
    }
}
