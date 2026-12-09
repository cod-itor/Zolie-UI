package com.zolie.app.core.preferences

enum class ThemeMode(val apiValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromApi(raw: String?): ThemeMode =
            entries.firstOrNull { it.apiValue.equals(raw?.trim(), ignoreCase = true) } ?: SYSTEM
    }
}