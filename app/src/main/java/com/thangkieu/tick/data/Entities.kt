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
)
