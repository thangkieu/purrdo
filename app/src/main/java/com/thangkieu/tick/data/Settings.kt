package com.thangkieu.tick.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** The six app colours from the design. */
enum class AppColor(val label: String, val seed: Int) {
    Ocean("Ocean", 0xFF1D6B86.toInt()),
    Forest("Forest", 0xFF2F6B3F.toInt()),
    Plum("Plum", 0xFF6B4C9A.toInt()),
    Clay("Clay", 0xFFA4502A.toInt()),
    Rose("Rose", 0xFFA3385E.toInt()),
    Slate("Slate", 0xFF3F5560.toInt());

    companion object {
        fun from(name: String?): AppColor = entries.firstOrNull { it.name == name } ?: Ocean
    }
}

/** Light, dark, or follow the phone. */
enum class ThemeMode(val label: String) {
    System("System"),
    Light("Light"),
    Dark("Dark");

    companion object {
        fun from(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: System
    }
}

data class AppSettings(
    val color: AppColor = AppColor.Ocean,
    val matchWallpaper: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.System,
    /** Ask "Delete this task?" before a task is removed. */
    val confirmDelete: Boolean = true,
) {
    fun isDark(systemDark: Boolean): Boolean = when (themeMode) {
        ThemeMode.System -> systemDark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
}

class SettingsStore(private val context: Context) {
    private val colorKey = stringPreferencesKey("color")
    private val wallpaperKey = booleanPreferencesKey("match_wallpaper")
    private val themeKey = stringPreferencesKey("theme_mode")
    private val confirmDeleteKey = booleanPreferencesKey("confirm_delete")

    val settings: Flow<AppSettings> = context.settingsStore.data.map {
        AppSettings(AppColor.from(it[colorKey]), it[wallpaperKey] ?: false, ThemeMode.from(it[themeKey]), it[confirmDeleteKey] ?: true)
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setColor(color: AppColor) {
        context.settingsStore.edit { it[colorKey] = color.name }
    }

    suspend fun setMatchWallpaper(on: Boolean) {
        context.settingsStore.edit { it[wallpaperKey] = on }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsStore.edit { it[themeKey] = mode.name }
    }

    suspend fun setConfirmDelete(on: Boolean) {
        context.settingsStore.edit { it[confirmDeleteKey] = on }
    }
}
