package com.thangkieu.tick.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [TaskEntity::class, SubtaskEntity::class, ListEntity::class, GoneEntity::class], version = 6, exportSchema = true)
abstract class TickDatabase : RoomDatabase() {
    abstract fun dao(): TickDao

    companion object {
        @Volatile private var instance: TickDatabase? = null

        /** Version 2 adds repeating tasks. Every task you already have is kept as it is. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN repeatRule TEXT")
            }
        }

        /** Version 3 adds priority. Every task you already have starts with no priority. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN priority INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Version 4 adds list icons. Every list you already have keeps its colour dot. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lists ADD COLUMN icon TEXT")
            }
        }

        /**
         * Version 5 gets every task and list ready for sync. The shared ids must match SyncIds, so a phone that
         * restores an old backup works out the same ones.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("tasks", "lists")) {
                    db.execSQL("ALTER TABLE $table ADD COLUMN uid TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                }
                db.execSQL("UPDATE tasks SET uid = 'task-' || createdAt || '-' || id, updatedAt = MAX(createdAt, COALESCE(doneAt, 0))")
                val taken = mutableSetOf<String>()
                db.query("SELECT id, name FROM lists ORDER BY id").use { c ->
                    while (c.moveToNext()) {
                        val uid = SyncIds.oldList(c.getString(1), c.getLong(0), taken).also { taken += it }
                        db.execSQL("UPDATE lists SET uid = ?, updatedAt = 1 WHERE id = ?", arrayOf<Any>(uid, c.getLong(0)))
                    }
                }
                db.execSQL("CREATE TABLE IF NOT EXISTS `gone` (`uid` TEXT NOT NULL, `at` INTEGER NOT NULL, PRIMARY KEY(`uid`))")
            }
        }

        /** Version 6 adds subtasks in a table of their own, so your tasks and lists aren't touched. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subtasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskId` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, `done` INTEGER NOT NULL, `position` INTEGER NOT NULL, `uid` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_subtasks_taskId` ON `subtasks` (`taskId`)")
            }
        }

        fun get(context: Context): TickDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, TickDatabase::class.java, "tick.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // Starter lists, so the list chips aren't empty on first open.
                        db.execSQL("INSERT INTO lists (name, color, position, uid) VALUES ('Personal', ${0xFF3B7D4F.toInt()}, 0, 'list-personal')")
                        db.execSQL("INSERT INTO lists (name, color, position, uid) VALUES ('Work', ${0xFF6B4C9A.toInt()}, 1, 'list-work')")
                        db.execSQL("INSERT INTO lists (name, color, position, uid) VALUES ('Groceries', ${0xFFB5562D.toInt()}, 2, 'list-groceries')")
                    }
                })
                .build()
                .also { instance = it }
        }
    }
}
