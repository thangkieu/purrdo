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
        val id = insertNew(task)
        edited()
        return id
    }

    suspend fun addAll(tasks: List<TaskEntity>) {
        tasks.forEach { insertNew(it) }
        edited()
    }

    private suspend fun insertNew(task: TaskEntity): Long {
        val id = dao.insert(task.copy(id = 0, uid = SyncIds.new(), updatedAt = System.currentTimeMillis()))
        dao.task(id)?.let { Reminders.schedule(context, it) }
        return id
    }

    /** Puts a deleted task back exactly as it was, same id included. */
    suspend fun restore(task: TaskEntity) {
        val back = task.copy(updatedAt = stamp(task.uid, task.updatedAt))
        dao.insert(back)
        Reminders.schedule(context, back)
        edited()
    }

    suspend fun update(task: TaskEntity) {
        if (save(task)) edited()
    }

    /** Saves a changed task with a new time on it. False when nothing changed, or the task is gone. */
    private suspend fun save(task: TaskEntity): Boolean {
        val now = dao.task(task.id) ?: return false
        val same = task.copy(uid = now.uid, updatedAt = now.updatedAt)
        if (same == now) return false
        val changed = same.copy(updatedAt = stamp(now.uid, now.updatedAt))
        dao.update(changed)
        Reminders.schedule(context, changed)
        return true
    }

    /** The time to put on a change: now, but always after what it replaces, even if another phone's clock runs ahead. */
    private suspend fun stamp(uid: String, last: Long): Long =
        maxOf(System.currentTimeMillis(), last + 1, (dao.goneAt(uid) ?: 0) + 1)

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
                    save(moved)
                    Reminders.dismiss(context, id)
                    edited()
                    return Advanced(t, moved)
                }
            }
        }
        val t = dao.task(id)
        if (t != null) save(t.copy(done = done, doneAt = if (done) System.currentTimeMillis() else null)) else Reminders.cancel(context, id)
        if (done) Reminders.dismiss(context, id)
        edited()
        return null
    }

    suspend fun delete(id: Long) {
        db.withTransaction {
            dao.task(id)?.let { dao.markGone(listOf(GoneEntity(it.uid, stamp(it.uid, it.updatedAt)))) }
            dao.delete(id)
        }
        Reminders.cancel(context, id)
        Reminders.dismiss(context, id)
        edited()
    }

    suspend fun addList(name: String, color: Int, icon: String? = null): Long {
        val id = dao.insertList(
            ListEntity(name = name, color = color, icon = icon, position = dao.maxListPosition() + 1, uid = SyncIds.new(), updatedAt = System.currentTimeMillis()),
        )
        edited()
        return id
    }

    suspend fun updateList(list: ListEntity) {
        val now = dao.list(list.id) ?: return
        val same = list.copy(uid = now.uid, updatedAt = now.updatedAt)
        if (same == now) return
        // Changing a starter list before syncing makes it a list of its own, so it can't rename the one on your other phone.
        val uid = if (untouchedStarter(now)) SyncIds.new() else now.uid
        dao.updateList(same.copy(uid = uid, updatedAt = stamp(uid, now.updatedAt)))
        edited()
    }

    suspend fun deleteList(id: Long) {
        db.withTransaction {
            // For the same reason, removing a starter list from a new phone doesn't remove it from the others.
            dao.list(id)?.let { if (!untouchedStarter(it)) dao.markGone(listOf(GoneEntity(it.uid, stamp(it.uid, it.updatedAt)))) }
            dao.clearList(id)
            dao.deleteListRow(id)
        }
        edited()
    }

    private suspend fun untouchedStarter(list: ListEntity) = list.updatedAt == 0L && !settingsStore.current().syncOn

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

    /**
     * Replaces every task and list with the backup's, and puts its settings back. With sync on, your other phones follow.
     * With sync off, the backup keeps its own times, so an old backup on a new phone can't undo newer work once it syncs.
     */
    suspend fun replaceWith(data: BackupData) {
        val syncing = settingsStore.current().syncOn
        val before = dao.allTasks()
        db.withTransaction {
            val last = dao.allTasks().associate { it.uid to it.updatedAt } + dao.allLists().associate { it.uid to it.updatedAt }
            var tasks = data.tasks
            var lists = data.lists
            val kept = (tasks.map { it.uid } + lists.map { it.uid }).toSet()
            if (syncing) {
                tasks = tasks.map { it.copy(updatedAt = stamp(it.uid, maxOf(it.updatedAt, last[it.uid] ?: 0))) }
                lists = lists.map { it.copy(updatedAt = stamp(it.uid, maxOf(it.updatedAt, last[it.uid] ?: 0))) }
                dao.markGone((last - kept).map { (uid, at) -> GoneEntity(uid, stamp(uid, at)) })
            } else {
                kept.chunked(500).forEach { dao.forgetGone(it) }
            }
            dao.deleteAllTasks()
            dao.deleteAllLists()
            dao.insertLists(lists)
            dao.insertTasks(tasks)
        }
        before.forEach { Reminders.cancel(context, it.id); Reminders.dismiss(context, it.id) }
        data.settings?.let { settingsStore.restoreFrom(it) }
        dao.allTasks().forEach { Reminders.schedule(context, it) }
        edited()
    }

    /** Everything this phone knows, in the form it sends to your other phones. */
    suspend fun syncState(): SyncState = db.withTransaction { readState() }

    private suspend fun readState(): SyncState {
        val lists = dao.allLists()
        val names = lists.associate { it.id to it.uid }
        return SyncState(
            lists = lists.associate { it.uid to it.copy(id = 0) },
            tasks = dao.allTasks().associate { it.uid to SyncTask(it.copy(id = 0, listId = null), names[it.listId]) },
            gone = dao.allGone().associate { it.uid to it.at },
        )
    }

    /** Brings in what your other phones changed, keeping whatever changed later here. */
    suspend fun mergeIn(others: List<SyncState>) {
        val removed = mutableListOf<Long>()
        val changed = mutableListOf<TaskEntity>()
        db.withTransaction {
            val mine = readState()
            val merged = others.fold(mine) { a, b -> a + b }
            if (merged == mine) return@withTransaction

            val listIds = dao.allLists().associate { it.uid to it.id }.toMutableMap()
            merged.lists.forEach { (uid, l) ->
                val id = listIds[uid]
                if (id == null) listIds[uid] = dao.insertList(l) else if (l != mine.lists[uid]) dao.updateList(l.copy(id = id))
            }
            val taskIds = dao.allTasks().associate { it.uid to it.id }
            merged.tasks.forEach { (uid, t) ->
                if (t == mine.tasks[uid]) return@forEach
                val row = t.row.copy(id = taskIds[uid] ?: 0, listId = t.list?.takeIf { it in merged.lists }?.let { listIds[it] })
                if (row.id == 0L) changed += row.copy(id = dao.insert(row)) else { dao.update(row); changed += row }
            }
            (mine.tasks.keys - merged.tasks.keys).forEach { uid -> taskIds[uid]?.let { dao.delete(it); removed += it } }
            (mine.lists.keys - merged.lists.keys).forEach { uid -> listIds[uid]?.let { dao.clearList(it); dao.deleteListRow(it) } }
            dao.markGone((merged.gone.entries - mine.gone.entries).map { GoneEntity(it.key, it.value) })
        }
        removed.forEach { Reminders.cancel(context, it); Reminders.dismiss(context, it) }
        changed.forEach {
            Reminders.schedule(context, it)
            if (it.done) Reminders.dismiss(context, it.id)
        }
        if (removed.isNotEmpty() || changed.isNotEmpty()) changed()
    }

    /** After a change to a task or list: redraws the widgets, and sends it to your other phones soon. */
    private suspend fun edited() {
        changed()
        if (settingsStore.current().syncOn) SyncWorker.soon(context)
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
