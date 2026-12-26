package com.thangkieu.tick.data

import com.thangkieu.tick.platform.AppContext
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [TaskEntity::class, SubtaskEntity::class, ListEntity::class, GoneEntity::class], version = 6, exportSchema = true)
abstract class TickDatabase : RoomDatabase() {
    abstract fun dao(): TickDao
}

/** The one database this app has open. */
expect fun tickDatabase(context: AppContext): TickDatabase

/** Runs [block] as one change: all of it is saved, or none of it. */
expect suspend fun <T> TickDatabase.inTransaction(block: suspend () -> T): T

/** Starter lists, so the list chips aren't empty on first open. */
internal val STARTER_LISTS = listOf(
    "INSERT INTO lists (name, color, position, uid) VALUES ('Personal', ${0xFF3B7D4F.toInt()}, 0, 'list-personal')",
    "INSERT INTO lists (name, color, position, uid) VALUES ('Work', ${0xFF6B4C9A.toInt()}, 1, 'list-work')",
    "INSERT INTO lists (name, color, position, uid) VALUES ('Groceries', ${0xFFB5562D.toInt()}, 2, 'list-groceries')",
)
