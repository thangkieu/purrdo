package com.thangkieu.tick.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [TaskEntity::class, ListEntity::class], version = 2, exportSchema = true)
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

        fun get(context: Context): TickDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, TickDatabase::class.java, "tick.db")
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // Starter lists, so the list chips aren't empty on first open.
                        db.execSQL("INSERT INTO lists (name, color, position) VALUES ('Personal', ${0xFF3B7D4F.toInt()}, 0)")
                        db.execSQL("INSERT INTO lists (name, color, position) VALUES ('Work', ${0xFF6B4C9A.toInt()}, 1)")
                        db.execSQL("INSERT INTO lists (name, color, position) VALUES ('Groceries', ${0xFFB5562D.toInt()}, 2)")
                    }
                })
                .build()
                .also { instance = it }
        }
    }
}
