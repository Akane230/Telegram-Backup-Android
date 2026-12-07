package com.example.telegrambackupandroid.ui.theme

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearancePreferencesTest {
    @Test
    fun savedModesAreObservableAcrossStoreInstances() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "appearance-test-${UUID.randomUUID()}"
        val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val writer = AppearancePreferences(preferences)
        try {
            withTimeout(5_000) {
                val observed = AppearancePreferences(preferences).mode.produceIn(this)
                try {
                    assertEquals(AppearanceMode.SYSTEM, observed.receive())
                    for (mode in listOf(AppearanceMode.DARK, AppearanceMode.SYSTEM, AppearanceMode.LIGHT)) {
                        writer.setMode(mode)
                        assertEquals(mode, observed.receive())
                        assertEquals(mode, AppearancePreferences(preferences).readMode())
                    }

                    assertTrue(preferences.edit().putString("mode", "future-mode").commit())
                    assertEquals(AppearanceMode.SYSTEM, observed.receive())
                    writer.setMode(AppearanceMode.DARK)
                    assertEquals(AppearanceMode.DARK, observed.receive())
                    assertTrue(preferences.edit().putInt("mode", 4).commit())
                    assertEquals(AppearanceMode.SYSTEM, observed.receive())
                    writer.setMode(AppearanceMode.LIGHT)
                    assertEquals(AppearanceMode.LIGHT, observed.receive())
                    assertTrue(preferences.edit().remove("mode").commit())
                    assertEquals(AppearanceMode.SYSTEM, observed.receive())
                } finally {
                    observed.cancel()
                }
            }
        } finally {
            context.deleteSharedPreferences(name)
        }
    }
}
