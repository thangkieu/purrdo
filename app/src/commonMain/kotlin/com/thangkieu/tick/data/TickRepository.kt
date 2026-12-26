package com.thangkieu.tick.data

import com.thangkieu.tick.platform.AppContext
import com.thangkieu.tick.reminders.Reminders
import com.thangkieu.tick.platform.refreshWidgets
import com.thangkieu.tick.platform.whole
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * A repeating task that moved to its next date when ticked, before and after, so Undo can put it back.
 * [cleared] are its subtasks that were ticked, and start again for the next date.
 */
data class Advanced(val before: TaskEntity, val after: TaskEntity, val cleared: List<Long> = emptyList())

/** Every change goes through here, so reminders and widgets always stay in step with the app. */
class TickRepository private constructor(private val context: AppContext) {
    private val db = tickDatabase(context)
    private val dao = db.dao()
    val settingsStore = SettingsStore(context)

    val tasks: Flow<List<TaskEntity>> = dao.observeTasks()
    val lists: Flow<List<ListEntity>> = dao.observeLists()
    val subtasks: Flow<List<SubtaskEntity>> = dao.observeSubtasks()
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

    /** Puts a deleted task and its subtasks back exactly as they were, same ids included. */
    suspend fun restore(task: TaskEntity, subtasks: List<SubtaskEntity>) {
        val back = task.copy(updatedAt = stamp(task.uid, task.updatedAt))
        db.inTransaction {
            dao.insert(back)
            dao.insertSubtasks(subtasks.map { it.copy(updatedAt = stamp(it.uid, it.updatedAt)) })
        }
        Reminders.schedule(context, back)
        edited()
    }

    /** Saves what you changed between [was] and [now], on top of whatever the task is by now. */
    suspend fun edit(was: TaskEntity, now: TaskEntity) {
        val saved = db.inTransaction { dao.task(now.id)?.let { save(it.withEdits(was, now)) } ?: false }
        if (saved) edited()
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
                    val cleared = dao.subtasksOf(id).filter { it.done }
                    db.inTransaction {
                        save(moved)
                        cleared.forEach { saveSubtask(it.copy(done = false)) }
                    }
                    Reminders.dismiss(context, id)
                    edited()
                    return Advanced(t, moved, cleared.map { it.id })
                }
            }
        }
        val t = dao.task(id)
        if (t != null) save(t.copy(done = done, doneAt = if (done) System.currentTimeMillis() else null)) else Reminders.cancel(context, id)
        if (done) Reminders.dismiss(context, id)
        edited()
        return null
    }

    /**
     * Deletes a task and its subtasks, and answers with those subtasks so Undo can put them back. Only the task is
     * remembered as deleted: if another phone changed it later and it stays, it keeps its subtasks.
     */
    suspend fun delete(id: Long): List<SubtaskEntity> {
        val subtasks = db.inTransaction {
            val subtasks = dao.subtasksOf(id)
            dao.task(id)?.let { dao.markGone(listOf(GoneEntity(it.uid, stamp(it.uid, it.updatedAt)))) }
            dao.delete(id)
            dao.deleteSubtasksOf(id)
            subtasks
        }
        Reminders.cancel(context, id)
        Reminders.dismiss(context, id)
        edited()
        return subtasks
    }

    /** Adds subtasks to the end of a task's list, in this order. */
    suspend fun addSubtasks(taskId: Long, titles: List<String>) {
        db.inTransaction {
            if (dao.task(taskId) == null) return@inTransaction
            val start = (dao.subtasksOf(taskId).maxOfOrNull { it.position } ?: -1) + 1
            val now = System.currentTimeMillis()
            dao.insertSubtasks(titles.mapIndexed { i, t -> SubtaskEntity(taskId = taskId, title = t, position = start + i, uid = SyncIds.new(), updatedAt = now) })
        }
        edited()
    }

    suspend fun renameSubtask(id: Long, title: String) = changeSubtasks(listOf(id)) { it.copy(title = title) }

    /** Ticks or unticks subtasks. The task itself stays as it is, also when the last one is ticked. */
    suspend fun setSubtasksDone(ids: List<Long>, done: Boolean) = changeSubtasks(ids) { it.copy(done = done) }

    private suspend fun changeSubtasks(ids: List<Long>, change: (SubtaskEntity) -> SubtaskEntity) {
        val any = db.inTransaction { ids.mapNotNull { dao.subtask(it) }.map { saveSubtask(change(it)) }.any { it } }
        if (any) edited()
    }

    /** Saves a changed subtask with a new time on it. False when nothing changed, or it is gone. */
    private suspend fun saveSubtask(subtask: SubtaskEntity): Boolean {
        val now = dao.subtask(subtask.id) ?: return false
        if (subtask == now) return false
        dao.updateSubtask(subtask.copy(updatedAt = stamp(now.uid, now.updatedAt)))
        return true
    }

    suspend fun deleteSubtask(id: Long) {
        db.inTransaction {
            dao.subtask(id)?.let { dao.markGone(listOf(GoneEntity(it.uid, stamp(it.uid, it.updatedAt)))) }
            dao.deleteSubtask(id)
        }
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
        db.inTransaction {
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
    suspend fun setRingAfterQuit(on: Boolean) = settingsStore.setRingAfterQuit(on)

    suspend fun setThemeMode(mode: ThemeMode) {
        settingsStore.setThemeMode(mode)
        changed()
    }

    suspend fun backupData(files: BackupPack.CoverFiles): BackupData {
        val s = settingsStore.current()
        val photos = s.photos.filter { files.photo(it.id).exists() }
        val covers = Covers(photos, s.photoId, photos.map { it.id }.filter { files.video(it).exists() }.toSet())
        return BackupData(System.currentTimeMillis(), dao.allTasks(), dao.allLists(), s, dao.allSubtasks(), covers)
    }

    /** Nothing here is yours yet: no tasks or photos, and only untouched starter lists. */
    suspend fun isEmpty(): Boolean =
        dao.allTasks().isEmpty() && dao.allLists().all { it.updatedAt == 0L } && settingsStore.current().photos.isEmpty()

    /**
     * Replaces every task, subtask and list with the backup's, and puts its settings and photos back. With sync on, your other phones follow.
     * With sync off, the backup keeps its own times, so an old backup on a new phone can't undo newer work once it syncs.
     */
    suspend fun replaceWith(data: BackupData) {
        val syncing = settingsStore.current().syncOn
        val before = dao.allTasks()
        db.inTransaction {
            val last = dao.allTasks().associate { it.uid to it.updatedAt } + dao.allLists().associate { it.uid to it.updatedAt } +
                dao.allSubtasks().associate { it.uid to it.updatedAt }
            var tasks = data.tasks
            var lists = data.lists
            var subtasks = data.subtasks
            val kept = (tasks.map { it.uid } + lists.map { it.uid } + subtasks.map { it.uid }).toSet()
            if (syncing) {
                tasks = tasks.map { it.copy(updatedAt = stamp(it.uid, maxOf(it.updatedAt, last[it.uid] ?: 0))) }
                lists = lists.map { it.copy(updatedAt = stamp(it.uid, maxOf(it.updatedAt, last[it.uid] ?: 0))) }
                subtasks = subtasks.map { it.copy(updatedAt = stamp(it.uid, maxOf(it.updatedAt, last[it.uid] ?: 0))) }
                dao.markGone((last - kept).map { (uid, at) -> GoneEntity(uid, stamp(uid, at)) })
            } else {
                kept.chunked(500).forEach { dao.forgetGone(it) }
            }
            dao.deleteAllTasks()
            dao.deleteAllLists()
            dao.deleteAllSubtasks()
            dao.insertLists(lists)
            dao.insertTasks(tasks)
            dao.insertSubtasks(subtasks)
        }
        before.forEach { Reminders.cancel(context, it.id); Reminders.dismiss(context, it.id) }
        data.settings?.let { settingsStore.restoreFrom(it, data.covers, System.currentTimeMillis()) }
        dao.allTasks().forEach { Reminders.schedule(context, it) }
        edited()
    }

    /** Everything this phone knows, in the form it sends to your other phones. */
    suspend fun syncState(): SyncState = db.inTransaction { readState() }

    private suspend fun readState(): SyncState {
        val lists = dao.allLists()
        val names = lists.associate { it.id to it.uid }
        val tasks = dao.allTasks()
        val taskNames = tasks.associate { it.id to it.uid }
        return SyncState(
            lists = lists.associate { it.uid to it.copy(id = 0) },
            tasks = tasks.associate { it.uid to SyncTask(it.copy(id = 0, listId = null), names[it.listId]) },
            gone = dao.allGone().associate { it.uid to it.at },
            subtasks = dao.allSubtasks().mapNotNull { s -> taskNames[s.taskId]?.let { s.uid to SyncSubtask(s.copy(id = 0, taskId = 0), it) } }.toMap(),
        )
    }

    /** Brings in what your other phones changed, keeping whatever changed later here. */
    suspend fun mergeIn(others: List<SyncState>) {
        val removed = mutableListOf<Long>()
        val changed = mutableListOf<TaskEntity>()
        db.inTransaction {
            val mine = readState()
            val merged = others.fold(mine) { a, b -> a + b }.withoutStrays()
            if (merged == mine) return@inTransaction

            val listIds = dao.allLists().associate { it.uid to it.id }.toMutableMap()
            merged.lists.forEach { (uid, l) ->
                val id = listIds[uid]
                if (id == null) listIds[uid] = dao.insertList(l) else if (l != mine.lists[uid]) dao.updateList(l.copy(id = id))
            }
            val taskIds = dao.allTasks().associate { it.uid to it.id }.toMutableMap()
            merged.tasks.forEach { (uid, t) ->
                if (t == mine.tasks[uid]) return@forEach
                val row = t.row.copy(id = taskIds[uid] ?: 0, listId = t.list?.takeIf { it in merged.lists }?.let { listIds[it] })
                if (row.id == 0L) changed += row.copy(id = dao.insert(row).also { taskIds[uid] = it }) else { dao.update(row); changed += row }
            }
            val subtaskIds = dao.allSubtasks().associate { it.uid to it.id }
            dao.insertSubtasks(
                merged.subtasks.filter { (uid, s) -> s != mine.subtasks[uid] }
                    .map { (uid, s) -> s.row.copy(id = subtaskIds[uid] ?: 0, taskId = taskIds.getValue(s.task)) },
            )
            (mine.subtasks.keys - merged.subtasks.keys).forEach { uid -> subtaskIds[uid]?.let { dao.deleteSubtask(it) } }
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
        if (settingsStore.current().syncOn) BackgroundSync.soon(context)
    }

    private suspend fun changed() {
        refreshWidgets(context)
    }

    companion object {
        @Volatile private var instance: TickRepository? = null
        fun get(context: AppContext): TickRepository = instance ?: synchronized(this) {
            instance ?: TickRepository(context.whole).also { instance = it }
        }
    }
}
