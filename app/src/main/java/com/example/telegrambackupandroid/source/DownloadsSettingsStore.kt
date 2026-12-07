package com.example.telegrambackupandroid.source

import android.content.Context

internal class DownloadsSettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("downloads_settings", Context.MODE_PRIVATE)

    fun read(): DownloadsConfiguration? {
        val saved = preferences.all
        val mode = saved[MODE] as? String
        val revision = saved[REVISION] as? String ?: return null
        return when (mode) {
            DownloadsMode.NEW_ONLY.name -> {
                val pathKeys = saved[BASELINE] as? Set<*> ?: return null
                val baseline = pathKeys.filterIsInstance<String>().toSet()
                if (baseline.size != pathKeys.size) return null
                DownloadsConfiguration(DownloadsMode.NEW_ONLY, baseline, revision)
            }
            DownloadsMode.INCLUDE_EXISTING.name -> DownloadsConfiguration(
                DownloadsMode.INCLUDE_EXISTING, emptySet(), revision
            )
            else -> null
        }
    }

    fun save(config: DownloadsConfiguration): Boolean = preferences.edit()
        .putString(MODE, config.mode.name)
        .putStringSet(BASELINE, config.baseline)
        .putString(REVISION, config.revision)
        .commit()

    fun remove(): Boolean = preferences.edit().clear().commit()

    fun isCurrent(config: DownloadsConfiguration): Boolean =
        preferences.getString(REVISION, null) == config.revision

    private companion object {
        const val MODE = "mode"
        const val BASELINE = "baseline"
        const val REVISION = "revision"
    }
}
