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

data class AppSettings(val color: AppColor = AppColor.Ocean, val matchWallpaper: Boolean = false)

class SettingsStore(private val context: Context) {
    private val colorKey = stringPreferencesKey("color")
    private val wallpaperKey = booleanPreferencesKey("match_wallpaper")

    val settings: Flow<AppSettings> = context.settingsStore.data.map {
        AppSettings(AppColor.from(it[colorKey]), it[wallpaperKey] ?: false)
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setColor(color: AppColor) {
        context.settingsStore.edit { it[colorKey] = color.name }
    }

    suspend fun setMatchWallpaper(on: Boolean) {
        context.settingsStore.edit { it[wallpaperKey] = on }
    }
}
