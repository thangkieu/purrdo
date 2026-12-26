package com.thangkieu.tick.data

import com.thangkieu.tick.platform.AppContext
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Where the settings are kept. One store for the whole app. */
expect val AppContext.settingsStore: DataStore<Preferences>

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

/** What sits behind the task list: nothing, one of Purrdo's own drawings, or your photo. */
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
    Blossoms("Blossoms"),
    Mai("Mai blossom"),
    RedPackets("Red packets"),
    LionDance("Lion dance");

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
    /** On a computer: open again for a reminder after you quit. */
    val ringAfterQuit: Boolean = true,
    val backdrop: Backdrop = Backdrop.None,
    /** How much the picture at the top is darkened, 0 to 0.7. */
    val dim: Float = 0f,
    /** How soft your photo is: 0 off, 1/3 light, 2/3 medium, 1 strong. */
    val blur: Float = 0f,
    /** Your header photos, the one showing now, and when it last changed. */
    val photos: List<PhotoRef> = emptyList(),
    val photoId: String? = null,
    val photoChangedAt: Long = 0L,
    val photoChange: PhotoChange = PhotoChange.Day,
    val photoTap: PhotoTap = PhotoTap.Next,
    /** Take the app's colour from the photo at the top. */
    val matchPhoto: Boolean = true,
    val falling: FallingEffect = FallingEffect.Off,
    /** Let the falling effect pile up on the title and the add button. Off until you turn it on. */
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
    /** Keep this phone's tasks the same as your other phones', through Drive. */
    val driveSync: Boolean = false,
    /** When the last sync went through, and what went wrong if the latest one didn't. */
    val driveSyncedAt: Long = 0L,
    val driveSyncProblem: String? = null,
    val sortMode: SortMode = SortMode.DatePriority,
    /** Headings for each day (or each priority when sorting by priority first). */
    val groupByDate: Boolean = true,
) {
    val syncOn: Boolean get() = driveConnected && driveSync

    /** The photo at the top now, or null when the background isn't a photo. */
    val photo: PhotoRef? get() = if (backdrop != Backdrop.Photo) null else photos.firstOrNull { it.id == photoId } ?: photos.firstOrNull()

    fun isDark(systemDark: Boolean): Boolean = when (themeMode) {
        ThemeMode.System -> systemDark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
}

class SettingsStore(private val context: AppContext) {
    private val colorKey = stringPreferencesKey("color")
    private val wallpaperKey = booleanPreferencesKey("match_wallpaper")
    private val themeKey = stringPreferencesKey("theme_mode")
    private val confirmDeleteKey = booleanPreferencesKey("confirm_delete")
    private val ringAfterQuitKey = booleanPreferencesKey("ring_after_quit")
    private val backdropKey = stringPreferencesKey("backdrop")
    // Not the old "backdrop_dim": that was a wash behind the tasks, this darkens the picture at the top.
    private val dimKey = floatPreferencesKey("photo_dim")
    private val blurKey = booleanPreferencesKey("backdrop_blur")
    private val blurLevelKey = floatPreferencesKey("backdrop_blur_level")
    // Only read, to bring over the one photo older versions kept.
    private val photoStampKey = longPreferencesKey("photo_stamp")
    private val photosKey = stringPreferencesKey("photos")
    private val photoIdKey = stringPreferencesKey("photo_id")
    private val photoChangedKey = longPreferencesKey("photo_changed_at")
    private val photoChangeKey = stringPreferencesKey("photo_change")
    private val photoTapKey = stringPreferencesKey("photo_tap")
    private val matchPhotoKey = booleanPreferencesKey("match_photo")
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
    private val driveSyncKey = booleanPreferencesKey("drive_sync")
    private val driveSyncedKey = longPreferencesKey("drive_synced_at")
    private val driveSyncProblemKey = stringPreferencesKey("drive_sync_problem")

    val settings: Flow<AppSettings> = context.settingsStore.data.map {
        AppSettings(
            color = AppColor.from(it[colorKey]),
            matchWallpaper = it[wallpaperKey] ?: false,
            themeMode = ThemeMode.from(it[themeKey]),
            confirmDelete = it[confirmDeleteKey] ?: true,
            ringAfterQuit = it[ringAfterQuitKey] ?: true,
            backdrop = Backdrop.from(it[backdropKey]),
            dim = it[dimKey] ?: 0f,
            // Before the slider, blur was on or off; on becomes Medium.
            blur = it[blurLevelKey] ?: if (it[blurKey] == true) BLUR_MEDIUM else 0f,
            photos = photosIn(it),
            photoId = it[photoIdKey],
            photoChangedAt = it[photoChangedKey] ?: 0L,
            photoChange = PhotoChange.from(it[photoChangeKey]),
            photoTap = PhotoTap.from(it[photoTapKey]),
            matchPhoto = it[matchPhotoKey] ?: true,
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
            driveSync = it[driveSyncKey] ?: false,
            driveSyncedAt = it[driveSyncedKey] ?: 0L,
            driveSyncProblem = it[driveSyncProblemKey],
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

    suspend fun setRingAfterQuit(on: Boolean) {
        context.settingsStore.edit { it[ringAfterQuitKey] = on }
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
            it.remove(driveSyncKey); it.remove(driveSyncedKey); it.remove(driveSyncProblemKey)
        }
    }

    suspend fun setDriveWeekly(on: Boolean) {
        context.settingsStore.edit { it[driveWeeklyKey] = on; it[driveFailsKey] = 0 }
    }

    suspend fun setDriveSync(on: Boolean) {
        context.settingsStore.edit { it[driveSyncKey] = on; it.remove(driveSyncProblemKey) }
    }

    /** Remembers how a sync went. [at] is null when it didn't go through. */
    suspend fun setSynced(at: Long?, problem: String?) {
        context.settingsStore.edit {
            // Drive may have been disconnected while the sync was running.
            if (it[driveConnectedKey] != true) return@edit
            if (at != null) it[driveSyncedKey] = at
            if (problem == null) it.remove(driveSyncProblemKey) else it[driveSyncProblemKey] = problem
        }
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

    /** Puts back the look and task settings from a backup, and its photos if it has [covers]. The weekly folder stays as it is. */
    suspend fun restoreFrom(b: AppSettings, covers: Covers?, now: Long) {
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
            it[photoChangeKey] = b.photoChange.name
            it[photoTapKey] = b.photoTap.name
            it[matchPhotoKey] = b.matchPhoto
            if (covers != null) {
                it[photosKey] = Photos.encode(covers.list)
                if (covers.shown == null) it.remove(photoIdKey) else it[photoIdKey] = covers.shown
                it[photoChangedKey] = now
            }
            it[backdropKey] = (if (b.backdrop == Backdrop.Photo && photosIn(it).isEmpty()) Backdrop.None else b.backdrop).name
            it[sortKey] = b.sortMode.name
            it[groupKey] = b.groupByDate
        }
    }

    private fun photosIn(p: Preferences): List<PhotoRef> =
        p[photosKey]?.let { Photos.decode(it) }
            ?: if ((p[photoStampKey] ?: 0L) != 0L) listOf(PhotoRef(Photos.FIRST_ID)) else emptyList()

    suspend fun setMatchPhoto(on: Boolean) {
        context.settingsStore.edit {
            it[matchPhotoKey] = on
            if (on) it[wallpaperKey] = false
        }
    }

    suspend fun setPhotoChange(mode: PhotoChange, now: Long) {
        context.settingsStore.edit {
            it[photoChangeKey] = mode.name
            it[photoChangedKey] = now
        }
    }

    suspend fun setPhotoTap(tap: PhotoTap) {
        context.settingsStore.edit { it[photoTapKey] = tap.name }
    }

    /** Adds photos, shows the first of them and switches the background to your photos. */
    suspend fun addPhotos(added: List<PhotoRef>, now: Long) {
        if (added.isEmpty()) return
        context.settingsStore.edit {
            it[photosKey] = Photos.encode(photosIn(it) + added)
            it[photoIdKey] = added.first().id
            it[photoChangedKey] = now
            it[backdropKey] = Backdrop.Photo.name
        }
    }

    /** Saves how one photo sits in the header. */
    suspend fun placePhoto(ref: PhotoRef) {
        context.settingsStore.edit { p ->
            p[photosKey] = Photos.encode(photosIn(p).map { if (it.id == ref.id) ref else it })
        }
    }

    suspend fun showPhoto(id: String, now: Long) {
        context.settingsStore.edit {
            it[photoIdKey] = id
            it[photoChangedKey] = now
            it[backdropKey] = Backdrop.Photo.name
        }
    }

    suspend fun setPhotoOrder(ids: List<String>) {
        context.settingsStore.edit { it[photosKey] = Photos.encode(Photos.reorder(photosIn(it), ids)) }
    }

    /** Takes a photo off the list. Its files stay, so [putBackPhoto] can undo it. Null when it wasn't there. */
    suspend fun removePhoto(id: String): RemovedPhoto? {
        var removed: RemovedPhoto? = null
        context.settingsStore.edit { p ->
            val old = photosIn(p)
            val index = old.indexOfFirst { it.id == id }
            if (index < 0) return@edit
            val showing = old.firstOrNull { it.id == p[photoIdKey] } ?: old.first()
            removed = RemovedPhoto(old[index], index, shown = showing.id == id && p[backdropKey] == Backdrop.Photo.name)
            val left = old.filter { it.id != id }
            // Removing the one on show moves on to the one after it.
            if ((p[photoIdKey] ?: old.firstOrNull()?.id) == id) {
                val next = Photos.next(old, id)?.id
                if (next != null && next != id) p[photoIdKey] = next else p.remove(photoIdKey)
            }
            p[photosKey] = Photos.encode(left)
            if (left.isEmpty() && p[backdropKey] == Backdrop.Photo.name) p[backdropKey] = Backdrop.None.name
        }
        return removed
    }

    /** Undoes [removePhoto]. */
    suspend fun putBackPhoto(removed: RemovedPhoto, now: Long) {
        context.settingsStore.edit {
            it[photosKey] = Photos.encode(Photos.putBack(photosIn(it), removed))
            if (removed.shown) {
                it[photoIdKey] = removed.ref.id
                it[photoChangedKey] = now
                it[backdropKey] = Backdrop.Photo.name
            }
        }
    }

    /** Moves on to the next photo when it's time to. */
    suspend fun changePhotoIfDue(now: Long, opened: Boolean) {
        val s = current()
        if (s.backdrop != Backdrop.Photo || s.photos.size < 2) return
        if (!Photos.isDue(s.photoChange, s.photoChangedAt, now, opened)) return
        showNextPhoto(now)
    }

    suspend fun showNextPhoto(now: Long) {
        val s = current()
        val next = Photos.next(s.photos, s.photo?.id) ?: return
        showPhoto(next.id, now)
    }
}

/** The blur slider's middle-high step; what an old "blur on" becomes. */
const val BLUR_MEDIUM = 2f / 3f
