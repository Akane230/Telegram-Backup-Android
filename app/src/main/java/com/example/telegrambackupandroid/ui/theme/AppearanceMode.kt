package com.example.telegrambackupandroid.ui.theme

internal enum class AppearanceMode(val storedValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    fun useDarkTheme(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun fromStored(value: String?): AppearanceMode = entries.firstOrNull { it.storedValue == value } ?: SYSTEM
    }
}
