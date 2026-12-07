package com.example.telegrambackupandroid.ui.theme

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

internal class AppearancePreferences(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("appearance", Context.MODE_PRIVATE))

    val mode: Flow<AppearanceMode> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == MODE || key == null) trySend(readMode())
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(readMode())
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.conflate().distinctUntilChanged()

    fun readMode(): AppearanceMode = AppearanceMode.fromStored(preferences.all[MODE] as? String)

    fun setMode(mode: AppearanceMode) {
        preferences.edit().putString(MODE, mode.storedValue).apply()
    }

    private companion object {
        const val MODE = "mode"
    }
}
