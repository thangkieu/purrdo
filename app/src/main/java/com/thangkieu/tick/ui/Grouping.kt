package com.thangkieu.tick.ui

import com.thangkieu.tick.data.SortMode
import com.thangkieu.tick.data.TaskEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What kind of heading a group has, which sets its colour. */
enum class GroupKind { Overdue, Today, Day, NoDate, Priority }

/** A heading over some open tasks: "Overdue", "Today · Wed 16 Dec", "High" and so on. */
data class TaskGroup(val key: String, val label: String, val kind: GroupKind, val tasks: List<TaskEntity>)

private val byDate = compareBy<TaskEntity, Long?>(nullsLast()) { it.dueDate }
private val byMinute = compareBy<TaskEntity, Int?>(nullsLast()) { it.dueMinute }
private val byHighFirst = compareByDescending<TaskEntity> { it.priority }
private val byCreated = compareBy<TaskEntity> { it.createdAt }

/** The order open tasks are shown in. Inside a day, untimed tasks come after timed ones. */
fun sortOpen(tasks: List<TaskEntity>, sort: SortMode): List<TaskEntity> = tasks.sortedWith(
    when (sort) {
        SortMode.DateTime -> byDate.then(byMinute).then(byCreated)
        SortMode.DatePriority -> byDate.then(byHighFirst).then(byMinute).then(byCreated)
        SortMode.PriorityDate -> byHighFirst.then(byDate).then(byMinute).then(byCreated)
    },
)

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

/**
 * Splits tasks already in order into headings. Date sorts group by day, with everything before
 * today under one Overdue heading; the priority-first sort groups by priority instead.
 */
fun groupOpen(sorted: List<TaskEntity>, today: LocalDate, sort: SortMode): List<TaskGroup> {
    val t = today.toEpochDay()
    val out = mutableListOf<TaskGroup>()
    var key: String? = null
    var bucket = mutableListOf<TaskEntity>()
    var label = ""
    var kind = GroupKind.Day
    fun flush() {
        if (key != null && bucket.isNotEmpty()) out += TaskGroup(key!!, label, kind, bucket)
    }
    for (task in sorted) {
        val k: String
        val l: String
        val kd: GroupKind
        if (sort == SortMode.PriorityDate) {
            k = "p${task.priority}"
            l = if (task.priority == 0) "No priority" else Priority.label(task.priority)
            kd = GroupKind.Priority
        } else {
            val d = task.dueDate
            when {
                d == null -> { k = "none"; l = "No date"; kd = GroupKind.NoDate }
                d < t -> { k = "overdue"; l = "Overdue"; kd = GroupKind.Overdue }
                d == t -> { k = "d$d"; l = "Today · " + today.format(dayFormat); kd = GroupKind.Today }
                d == t + 1 -> { k = "d$d"; l = "Tomorrow · " + LocalDate.ofEpochDay(d).format(dayFormat); kd = GroupKind.Day }
                else -> { k = "d$d"; l = LocalDate.ofEpochDay(d).format(dayFormat); kd = GroupKind.Day }
            }
        }
        if (k != key) {
            flush()
            key = k; label = l; kind = kd; bucket = mutableListOf()
        }
        bucket += task
    }
    flush()
    return out
}
