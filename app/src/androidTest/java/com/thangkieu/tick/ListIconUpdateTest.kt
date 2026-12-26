package com.thangkieu.tick

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.tick.data.BackupData
import com.thangkieu.tick.data.BackupFormat
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.SubtaskEntity
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.TickDatabase
import com.thangkieu.tick.data.TickDatabases
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the emulator: updating the app must keep every list and task, and backups must carry the icon. */
@RunWith(AndroidJUnit4::class)
class ListIconUpdateTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    /** The database exactly as version 3 of it (Purrdo 1.2 and 1.3 betas) made it, from schemas/3.json. */
    private val version3 = listOf(
            "CREATE TABLE IF NOT EXISTS `tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `notes` TEXT NOT NULL, `dueDate` INTEGER, `dueMinute` INTEGER, `remind` INTEGER NOT NULL, `remindOffset` INTEGER NOT NULL, `listId` INTEGER, `done` INTEGER NOT NULL, `doneAt` INTEGER, `createdAt` INTEGER NOT NULL, `repeatRule` TEXT, `priority` INTEGER NOT NULL DEFAULT 0)",
            "CREATE INDEX IF NOT EXISTS `index_tasks_listId` ON `tasks` (`listId`)",
            "CREATE TABLE IF NOT EXISTS `lists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `color` INTEGER NOT NULL, `position` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '4e21176b33f60f154fb262a4cccde77b')",
    )

    @Test
    fun listsAndTasksSurviveTheUpdate() = runBlocking {
        val name = "update-test.db"
        ctx.deleteDatabase(name)
        val file = ctx.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            version3.forEach(old::execSQL)
            old.execSQL("INSERT INTO lists (id, name, color, position) VALUES (7, 'Groceries', -4893139, 2)")
            old.execSQL("INSERT INTO tasks (id, title, notes, remind, remindOffset, listId, done, createdAt, priority) VALUES (5, 'Buy eggs', '', 0, 0, 7, 0, 123, 3)")
            old.version = 3
        }
        val db = Room.databaseBuilder(ctx, TickDatabase::class.java, name)
            .addMigrations(TickDatabases.MIGRATION_1_2, TickDatabases.MIGRATION_2_3, TickDatabases.MIGRATION_3_4, TickDatabases.MIGRATION_4_5, TickDatabases.MIGRATION_5_6)
            .build()
        try {
            val list = ListEntity(id = 7, name = "Groceries", color = -4893139, position = 2, uid = "list-groceries", updatedAt = 1)
            assertEquals(listOf(list), db.dao().allLists())
            val task = db.dao().allTasks().single()
            assertEquals(listOf("Buy eggs", 7L, 3, "task-123-5", 123L), listOf(task.title, task.listId, task.priority, task.uid, task.updatedAt))

            val edited = list.copy(name = "Market", color = -1, icon = "shopping_cart")
            db.dao().updateList(edited)
            assertEquals(listOf(edited), db.dao().allLists())
            assertEquals(7L, db.dao().allTasks().single().listId)

            val step = SubtaskEntity(id = 1, taskId = 5, title = "Free range", uid = "s", updatedAt = 1)
            db.dao().insertSubtasks(listOf(step))
            assertEquals(listOf(step), db.dao().subtasksOf(5))
        } finally {
            db.close()
            ctx.deleteDatabase(name)
        }
    }

    @Test
    fun backupsCarryTheIconAndOldOnesStillOpen() {
        val lists = listOf(ListEntity(1, "Pets", 5, 0, "pets", "a", 1), ListEntity(2, "Plain", 6, 1, null, "b", 1))
        val json = BackupFormat.toJson(BackupData(1, listOf(TaskEntity(id = 1, title = "Vet", listId = 1)), lists, null))
        assertEquals(lists, BackupFormat.fromJson(json)?.lists)

        val old = """{"app":"Purrdo","format":1,"savedAt":1,"lists":[{"id":1,"name":"Pets","color":5,"position":0}],"tasks":[]}"""
        assertNull(BackupFormat.fromJson(old)!!.lists.single().icon)
    }
}
