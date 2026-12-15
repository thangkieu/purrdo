package com.thangkieu.tick

import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.reminders.Reminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RemindersTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private val day = LocalDate.of(2026, 12, 16)

    private fun millis(h: Int, m: Int) = day.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun noReminderWhenOff() {
        assertNull(Reminders.triggerAt(TaskEntity(title = "x", dueDate = day.toEpochDay(), remind = false), zone))
    }

    @Test
    fun dateWithoutTimeRemindsAtNine() {
        val t = TaskEntity(title = "x", dueDate = day.toEpochDay(), remind = true)
        assertEquals(millis(9, 0), Reminders.triggerAt(t, zone))
    }

    @Test
    fun offsetComesBeforeTheTime() {
        val t = TaskEntity(title = "x", dueDate = day.toEpochDay(), dueMinute = 15 * 60, remind = true, remindOffset = 10)
        assertEquals(millis(14, 50), Reminders.triggerAt(t, zone))
    }

    @Test
    fun doneTasksDontRemind() {
        val t = TaskEntity(title = "x", dueDate = day.toEpochDay(), remind = true, done = true)
        assertNull(Reminders.triggerAt(t, zone))
    }
}
