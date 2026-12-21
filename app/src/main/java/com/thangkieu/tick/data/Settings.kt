package com.thangkieu.tick.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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

/** Home banner. Keep the stored names for compatibility with background preferences. */
enum class Backdrop(val label: String) {
    None("None"),
    Dawn("Dawn"),
    Waves("Waves"),
    Paper("Paper"),
    Night("Night"),
    Photo("Photo");

    companion object {
        fun from(name: String?): Backdrop = entries.firstOrNull { it.name == name } ?: None
        val builtIn = listOf(Dawn, Waves, Paper, Night)
    }
}

/** Something that drifts down behind your tasks. */
enum class FallingEffect(val label: String) {
    Off("Off"),
    Snow("Snow"),
    Leaves("Leaves"),
    Blossoms("Blossoms");

    companion object {
        fun from(name: String?): FallingEffect = entries.firstOrNull { it.name == name } ?: Off
    }
}

/** How the open tasks are put in order. */
enum class SortMode(val label: String, val hint: String) {
    DatePriority("Date, then priority", "Each day shows High first, then by time"),
    DateTime("Date, then time", "Today's order: by time"),
    PriorityDate("Priority, then date", "All High tasks first, whatever the day");

    companion object {
        fun from(name: String?): SortMode = entries.firstOrNull { it.name == name } ?: DatePriority
    }
}

data class AppSettings(
    val color: AppColor = AppColor.Ocean,
    val matchWallpaper: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.System,
    /** Ask "Delete this task?" before a task is removed. */
    val confirmDelete: Boolean = true,
    val backdrop: Backdrop = Backdrop.None,
    /** How much the background is washed out, 0 to 0.7. */
    val dim: Float = 0.3f,
    /** Legacy background blur retained for existing settings. Covers are always sharp. */
    val blur: Float = 0f,
    /** Your photo's zoom (1 = fill the cover) and how far it is moved, as fractions of the cover size. */
    val photoScale: Float = 1f,
    val photoX: Float = 0f,
    val photoY: Float = 0f,
    /** Changes each time a new photo is saved, so the app loads the new file. */
    val photoStamp: Long = 0L,
    val falling: FallingEffect = FallingEffect.Off,
    /** Let the falling effect pile up on the title, the talk card and the tab bar. Off until you turn it on. */
    val pileUp: Boolean = false,
    /** Whether the Completed section under a list is open. Closed until you open it. */
    val showCompleted: Boolean = false,
    /** The phone folder the weekly backup goes to, or null when the weekly backup is off. */
    val weeklyFolder: String? = null,
    /** When the last backup was saved, in milliseconds, or 0 for never. */
    val lastBackupAt: Long = 0L,
    /** Google Drive backup: whether it's connected, the account's email, and the weekly switch. */
    val driveConnected: Boolean = false,
    val driveEmail: String? = null,
    val driveWeekly: Boolean = true,
    /** When the last Drive backup was saved, and how many copies the folder had then. */
    val driveLastAt: Long = 0L,
    val driveCount: Int = 0,
    /** Weekly Drive backups that didn't go through in a row. */
    val driveFails: Int = 0,
    val sortMode: SortMode = SortMode.DatePriority,
    /** Headings for each day (or each priority when sorting by priority first). */
    val groupByDate: Boolean = true,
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
    private val backdropKey = stringPreferencesKey("backdrop")
    private val dimKey = floatPreferencesKey("backdrop_dim")
    private val blurKey = booleanPreferencesKey("backdrop_blur")
    private val blurLevelKey = floatPreferencesKey("backdrop_blur_level")
    private val photoScaleKey = floatPreferencesKey("photo_scale")
    private val photoXKey = floatPreferencesKey("photo_x")
    private val photoYKey = floatPreferencesKey("photo_y")
    private val photoStampKey = longPreferencesKey("photo_stamp")
    private val fallingKey = stringPreferencesKey("falling_effect")
    private val pileUpKey = booleanPreferencesKey("pile_up")
    private val showCompletedKey = booleanPreferencesKey("show_completed")
    private val weeklyFolderKey = stringPreferencesKey("weekly_backup_folder")
    private val lastBackupKey = longPreferencesKey("last_backup_at")
    private val driveConnectedKey = booleanPreferencesKey("drive_connected")
    private val driveEmailKey = stringPreferencesKey("drive_email")
    private val driveWeeklyKey = booleanPreferencesKey("drive_weekly")
    private val driveLastKey = longPreferencesKey("drive_last_at")
    private val driveCountKey = androidx.datastore.preferences.core.intPreferencesKey("drive_count")
    private val sortKey = stringPreferencesKey("sort_mode")
    private val groupKey = booleanPreferencesKey("group_by_date")
    private val driveFailsKey = androidx.datastore.preferences.core.intPreferencesKey("drive_fails")

    val settings: Flow<AppSettings> = context.settingsStore.data.map {
        AppSettings(
            color = AppColor.from(it[colorKey]),
            matchWallpaper = it[wallpaperKey] ?: false,
            themeMode = ThemeMode.from(it[themeKey]),
            confirmDelete = it[confirmDeleteKey] ?: true,
            backdrop = Backdrop.from(it[backdropKey]),
            dim = it[dimKey] ?: 0.3f,
            // Before the slider, blur was on or off; on becomes Medium.
            blur = it[blurLevelKey] ?: if (it[blurKey] == true) BLUR_MEDIUM else 0f,
            photoScale = it[photoScaleKey] ?: 1f,
            photoX = it[photoXKey] ?: 0f,
            photoY = it[photoYKey] ?: 0f,
            photoStamp = it[photoStampKey] ?: 0L,
            falling = FallingEffect.from(it[fallingKey]),
            pileUp = it[pileUpKey] ?: false,
            showCompleted = it[showCompletedKey] ?: false,
            weeklyFolder = it[weeklyFolderKey],
            lastBackupAt = it[lastBackupKey] ?: 0L,
            driveConnected = it[driveConnectedKey] ?: false,
            driveEmail = it[driveEmailKey],
            driveWeekly = it[driveWeeklyKey] ?: true,
            driveLastAt = it[driveLastKey] ?: 0L,
            driveCount = it[driveCountKey] ?: 0,
            driveFails = it[driveFailsKey] ?: 0,
            sortMode = SortMode.from(it[sortKey]),
            groupByDate = it[groupKey] ?: true,
        )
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

    suspend fun setBackdrop(b: Backdrop) {
        context.settingsStore.edit { it[backdropKey] = b.name }
    }

    suspend fun setDim(dim: Float) {
        context.settingsStore.edit { it[dimKey] = dim.coerceIn(0f, 0.7f) }
    }

    suspend fun setFalling(effect: FallingEffect) {
        context.settingsStore.edit { it[fallingKey] = effect.name }
    }

    suspend fun setPileUp(on: Boolean) {
        context.settingsStore.edit { it[pileUpKey] = on }
    }

    suspend fun setShowCompleted(on: Boolean) {
        context.settingsStore.edit { it[showCompletedKey] = on }
    }

    suspend fun setSortMode(mode: SortMode) {
        context.settingsStore.edit { it[sortKey] = mode.name }
    }

    suspend fun setGroupByDate(on: Boolean) {
        context.settingsStore.edit { it[groupKey] = on }
    }

    suspend fun setBlur(level: Float) {
        context.settingsStore.edit { it[blurLevelKey] = level.coerceIn(0f, 1f) }
    }

    suspend fun setWeeklyFolder(uri: String?) {
        context.settingsStore.edit { if (uri == null) it.remove(weeklyFolderKey) else it[weeklyFolderKey] = uri }
    }

    suspend fun setLastBackup(at: Long) {
        context.settingsStore.edit { it[lastBackupKey] = at }
    }

    suspend fun setDriveConnected(email: String?) {
        context.settingsStore.edit {
            it[driveConnectedKey] = true
            if (email == null) it.remove(driveEmailKey) else it[driveEmailKey] = email
            it[driveWeeklyKey] = true
            it[driveFailsKey] = 0
        }
    }

    suspend fun clearDrive() {
        context.settingsStore.edit {
            it.remove(driveConnectedKey); it.remove(driveEmailKey); it.remove(driveWeeklyKey)
            it.remove(driveLastKey); it.remove(driveCountKey); it.remove(driveFailsKey)
        }
    }

    suspend fun setDriveWeekly(on: Boolean) {
        context.settingsStore.edit { it[driveWeeklyKey] = on; it[driveFailsKey] = 0 }
    }

    suspend fun setDriveSaved(at: Long, count: Int) {
        context.settingsStore.edit { it[driveLastKey] = at; it[driveCountKey] = count; it[driveFailsKey] = 0 }
    }

    /** Counts one more weekly Drive backup that didn't go through, and returns the new count. */
    suspend fun addDriveFail(): Int {
        var n = 0
        context.settingsStore.edit { n = (it[driveFailsKey] ?: 0) + 1; it[driveFailsKey] = n }
        return n
    }

    /** Puts back the look and task settings from a backup. The photo and the weekly folder stay as they are. */
    suspend fun restoreFrom(b: AppSettings) {
        context.settingsStore.edit {
            it[colorKey] = b.color.name
            it[wallpaperKey] = b.matchWallpaper
            it[themeKey] = b.themeMode.name
            it[confirmDeleteKey] = b.confirmDelete
            it[dimKey] = b.dim.coerceIn(0f, 0.7f)
            it[blurLevelKey] = b.blur.coerceIn(0f, 1f)
            it[fallingKey] = b.falling.name
            it[pileUpKey] = b.pileUp
            it[showCompletedKey] = b.showCompleted
            it[photoScaleKey] = b.photoScale
            it[photoXKey] = b.photoX
            it[photoYKey] = b.photoY
            it[backdropKey] = b.backdrop.name
            it[sortKey] = b.sortMode.name
            it[groupKey] = b.groupByDate
        }
    }

    /** Saves the photo's fit and look, and switches the background to it. */
    suspend fun setPhoto(scale: Float, x: Float, y: Float, dim: Float, blur: Float, stamp: Long?) {
        context.settingsStore.edit {
            it[photoScaleKey] = scale
            it[photoXKey] = x
            it[photoYKey] = y
            it[dimKey] = dim.coerceIn(0f, 0.7f)
            it[blurLevelKey] = blur.coerceIn(0f, 1f)
            if (stamp != null) it[photoStampKey] = stamp
            it[backdropKey] = Backdrop.Photo.name
        }
    }
}

/** The blur slider's middle-high step; what an old "blur on" becomes. */
const val BLUR_MEDIUM = 2f / 3f
