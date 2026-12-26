package com.thangkieu.tick.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.thangkieu.tick.platform.AppContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

actual val AppContext.settingsStore: DataStore<Preferences> get() = settings

/** The Mac app began at version 6 of the database, so there is nothing older to bring up to date. */
actual fun tickDatabase(context: AppContext): TickDatabase =
    Room.databaseBuilder<TickDatabase>(File(context.folder, "tick.db").path)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addCallback(object : RoomDatabase.Callback() {
            override fun onCreate(connection: SQLiteConnection) {
                STARTER_LISTS.forEach { connection.execSQL(it) }
            }
        })
        .build()

actual suspend fun <T> TickDatabase.inTransaction(block: suspend () -> T): T = useWriterConnection { it.immediateTransaction { block() } }

/** Runs while Purrdo is open. What didn't go up before you quit goes up the next time it opens. */
actual object BackgroundSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var next: Job? = null
    private var regular: Job? = null

    @Synchronized
    actual fun soon(context: AppContext) {
        next?.cancel()
        next = scope.launch {
            delay(5_000)
            DriveSync.run(context)
        }
    }

    @Synchronized
    actual fun keepGoing(context: AppContext) {
        if (regular?.isActive == true) return
        regular = scope.launch {
            while (true) {
                delay(30 * 60_000)
                DriveSync.run(context)
            }
        }
    }

    @Synchronized
    actual fun stop(context: AppContext) {
        next?.cancel()
        regular?.cancel()
    }
}

actual object BackupFiles {
    private const val KEEP = 5

    actual fun safetyFile(context: AppContext) = File(context.folder, "before-restore.json")

    actual fun write(context: AppContext, place: String, json: String): Boolean = runCatching { File(place).writeText(json) }.isSuccess

    actual fun read(context: AppContext, place: String): String? = runCatching { File(place).readText() }.getOrNull()

    actual fun keepFolder(context: AppContext, folder: String) {}

    actual fun releaseFolder(context: AppContext, folder: String) {}

    actual fun writeToFolder(context: AppContext, folder: String, name: String, json: String): Boolean {
        if (!write(context, File(folder, name).path, json)) return false
        // The names carry the date and time, so sorting by name puts the newest last.
        File(folder).listFiles { f -> f.name.startsWith("purrdo-backup-") && f.name.endsWith(".json") }.orEmpty()
            .sortedBy { it.name }.dropLast(KEEP).forEach { it.delete() }
        return true
    }
}
