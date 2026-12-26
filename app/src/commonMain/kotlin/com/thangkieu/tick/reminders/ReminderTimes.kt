package com.thangkieu.tick.reminders

import com.thangkieu.tick.data.TaskEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

const val SNOOZE_MINUTES = 10L

/** Tasks with a date but no time remind at 9 AM. */
private const val DEFAULT_MINUTE = 9 * 60

/** When the reminder for this task should fire, in epoch millis, or null if it has none. */
fun reminderAt(task: TaskEntity, zone: ZoneId = ZoneId.systemDefault()): Long? {
    if (!task.remind || task.done) return null
    val day = task.dueDate ?: return null
    val minute = task.dueMinute ?: DEFAULT_MINUTE
    return LocalDate.ofEpochDay(day)
        .atTime(minute / 60, minute % 60)
        .minusMinutes(task.remindOffset.toLong())
        .atZone(zone)
        .toInstant()
        .toEpochMilli()
}

/** When the task is due, the way a reminder says it. */
fun reminderText(task: TaskEntity): String {
    val day = task.dueDate ?: return "Reminder"
    val date = LocalDate.ofEpochDay(day)
    val today = LocalDate.now()
    val dayText = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
    }
    val m = task.dueMinute ?: return dayText
    return "$dayText, " + LocalTime.of(m / 60, m % 60).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
}
