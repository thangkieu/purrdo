package com.thangkieu.tick.data

import android.content.Context
import com.thangkieu.tick.reminders.Reminders
import com.thangkieu.tick.widgets.WidgetUpdater
import kotlinx.coroutines.flow.Flow

/** Every change goes through here, so reminders and widgets always stay in step with the app. */
class TickRepository private constructor(private val context: Context) {
    private val dao = TickDatabase.get(context).dao()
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

    suspend fun setDone(id: Long, done: Boolean) {
        dao.setDone(id, done, if (done) System.currentTimeMillis() else null)
        val t = dao.task(id)
        if (t != null) Reminders.schedule(context, t) else Reminders.cancel(context, id)
        if (done) Reminders.dismiss(context, id)
        changed()
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        Reminders.cancel(context, id)
        Reminders.dismiss(context, id)
        changed()
    }

    suspend fun addList(name: String, color: Int): Long {
        val id = dao.insertList(ListEntity(name = name, color = color, position = dao.maxListPosition() + 1))
        changed()
        return id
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
