package com.thangkieu.tick.data

import android.content.Context
import com.thangkieu.tick.reminders.Reminders
import com.thangkieu.tick.widgets.WidgetUpdater
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** A repeating task that moved to its next date when ticked, before and after, so Undo can put it back. */
data class Advanced(val before: TaskEntity, val after: TaskEntity)

/** Every change goes through here, so reminders and widgets always stay in step with the app. */
class TickRepository private constructor(private val context: Context) {
    private val db = TickDatabase.get(context)
    private val dao = db.dao()
    val settingsStore = SettingsStore(context)

    val tasks: Flow<List<TaskEntity>> = dao.observeTasks()
    val lists: Flow<List<ListEntity>> = dao.observeLists()
    val settings: Flow<AppSettings> = settingsStore.settings

    suspend fun task(id: Long) = dao.task(id)
    suspend fun allTasks() = dao.allTasks()
    suspend fun allLists() = dao.allLists()

    suspend fun add(task: TaskEntity): Long {
        val id = dao.insert(task.copy(id = 0))
        dao.task(id)?.let { Reminders.schedule(context, it) }
        changed()
        return id
    }

    suspend fun addAll(tasks: List<TaskEntity>) {
        tasks.forEach { t ->
            val id = dao.insert(t.copy(id = 0))
            dao.task(id)?.let { Reminders.schedule(context, it) }
        }
        changed()
    }

    /** Puts a deleted task back exactly as it was, same id included. */
    suspend fun restore(task: TaskEntity) {
        dao.insert(task)
        Reminders.schedule(context, task)
        changed()
    }

    suspend fun update(task: TaskEntity) {
        dao.update(task)
        Reminders.schedule(context, task)
        changed()
    }

    /**
     * Ticks or unticks a task. A repeating task moves to its next date instead of being done,
     * until its repeat runs out; then it is done like any other.
     */
    suspend fun setDone(id: Long, done: Boolean): Advanced? {
        if (done) {
            val t = dao.task(id)
            val rule = Repeat.decode(t?.repeatRule)
            if (t != null && rule != null && !t.done) {
                val today = LocalDate.now()
                val due = t.dueDate?.let { LocalDate.ofEpochDay(it) } ?: today
                val step = rule.advance(due, today)
                if (step != null) {
                    val moved = t.copy(dueDate = step.first.toEpochDay(), repeatRule = step.second.encode())
                    dao.update(moved)
                    Reminders.dismiss(context, id)
                    Reminders.schedule(context, moved)
                    changed()
                    return Advanced(t, moved)
                }
            }
        }
        dao.setDone(id, done, if (done) System.currentTimeMillis() else null)
        val t = dao.task(id)
        if (t != null) Reminders.schedule(context, t) else Reminders.cancel(context, id)
        if (done) Reminders.dismiss(context, id)
        changed()
        return null
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        Reminders.cancel(context, id)
        Reminders.dismiss(context, id)
        changed()
    }

    suspend fun addList(name: String, color: Int, icon: String? = null): Long {
        val id = dao.insertList(ListEntity(name = name, color = color, icon = icon, position = dao.maxListPosition() + 1))
        changed()
        return id
    }

    suspend fun updateList(list: ListEntity) {
        dao.updateList(list)
        changed()
    }

    suspend fun deleteList(id: Long) {
        dao.clearList(id)
        dao.deleteListRow(id)
        changed()
    }

    suspend fun setColor(color: AppColor) {
        settingsStore.setColor(color)
        changed()
    }

    suspend fun setMatchWallpaper(on: Boolean) {
        settingsStore.setMatchWallpaper(on)
        changed()
    }

    suspend fun setConfirmDelete(on: Boolean) = settingsStore.setConfirmDelete(on)

    suspend fun setThemeMode(mode: ThemeMode) {
        settingsStore.setThemeMode(mode)
        changed()
    }

    suspend fun backupData(): BackupData =
        BackupData(System.currentTimeMillis(), dao.allTasks(), dao.allLists(), settingsStore.current())

    /** Replaces every task and list with the backup's, and puts its settings back. */
    suspend fun replaceWith(data: BackupData) {
        dao.allTasks().forEach { Reminders.cancel(context, it.id); Reminders.dismiss(context, it.id) }
        db.withTransaction {
            dao.deleteAllTasks()
            dao.deleteAllLists()
            dao.insertLists(data.lists)
            dao.insertTasks(data.tasks)
        }
        data.settings?.let { settingsStore.restoreFrom(it) }
        dao.allTasks().forEach { Reminders.schedule(context, it) }
        changed()
    }

    private suspend fun changed() {
        WidgetUpdater.refresh(context)
    }

    companion object {
        @Volatile private var instance: TickRepository? = null
        fun get(context: Context): TickRepository = instance ?: synchronized(this) {
            instance ?: TickRepository(context.applicationContext).also { instance = it }
        }
    }
}
