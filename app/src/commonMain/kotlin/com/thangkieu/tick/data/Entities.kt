package com.thangkieu.tick.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tasks", indices = [Index("listId")])
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    /** Due day as epoch day, or null for no date. */
    val dueDate: Long? = null,
    /** Due time as minutes after midnight, or null for no time. */
    val dueMinute: Int? = null,
    val remind: Boolean = false,
    /** How many minutes before the due time the reminder fires. */
    val remindOffset: Int = 0,
    val listId: Long? = null,
    val done: Boolean = false,
    val doneAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** How the task repeats, as [Repeat.encode] writes it, or null when it doesn't. */
    val repeatRule: String? = null,
    /** 0 none, 1 low, 2 medium, 3 high. */
    @ColumnInfo(defaultValue = "0") val priority: Int = 0,
    /** The task's id on every phone it syncs to; [id] is only this phone's. */
    @ColumnInfo(defaultValue = "") val uid: String = "",
    /** When it last changed, so the later change wins when two phones changed it. */
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
)

@Entity(tableName = "lists")
data class ListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** ARGB colour of the list's dot. */
    val color: Int,
    val position: Int = 0,
    /** The key of the list's icon, or null for just the colour dot. */
    val icon: String? = null,
    /** The list's id on every phone it syncs to. */
    @ColumnInfo(defaultValue = "") val uid: String = "",
    /** When it last changed. 0 for a starter list you haven't touched. */
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
)

/**
 * This task with only the details that differ between [was] and [now] taken over. Everything else stays, so an edit
 * made here doesn't undo what another phone changed meanwhile.
 */
fun TaskEntity.withEdits(was: TaskEntity, now: TaskEntity): TaskEntity {
    fun <T> pick(get: (TaskEntity) -> T): T = if (get(was) != get(now)) get(now) else get(this)
    return copy(
        title = pick { it.title },
        notes = pick { it.notes },
        dueDate = pick { it.dueDate },
        dueMinute = pick { it.dueMinute },
        remind = pick { it.remind },
        remindOffset = pick { it.remindOffset },
        listId = pick { it.listId },
        repeatRule = pick { it.repeatRule },
        priority = pick { it.priority },
    )
}

/** One step of a task, ticked off by itself. */
@Entity(tableName = "subtasks", indices = [Index("taskId")])
data class SubtaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The [TaskEntity.id] it belongs to, on this phone. */
    val taskId: Long,
    val title: String,
    val done: Boolean = false,
    val position: Int = 0,
    /** The subtask's id on every phone it syncs to. */
    val uid: String,
    /** When it last changed, so the later change wins when two phones changed it. */
    val updatedAt: Long,
)

/** A deleted task, subtask or list, remembered so another phone's copy doesn't bring it back. */
@Entity(tableName = "gone")
data class GoneEntity(@PrimaryKey val uid: String, val at: Long)
