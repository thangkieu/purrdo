package com.thangkieu.tick

import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.reminders.Reminders
import com.thangkieu.tick.reminders.reminderAt
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** The Mac keeps its own list of what rings when. */
class DesktopRemindersTest {
    private fun task(id: Long, minute: Int) =
        TaskEntity(id = id, title = "x", dueDate = LocalDate.of(2040, 1, 2).toEpochDay(), dueMinute = minute, remind = true)

    @Test
    fun ringsOnceAtItsTime() {
        val late = task(9_001, 600)
        val early = task(9_002, 540)
        val at = reminderAt(late)!!
        Reminders.schedule(late, 0)
        Reminders.schedule(early, 0)
        assertEquals(listOf(9_002L), Reminders.takeDue(at - 1))
        // The Mac slept past the time: it still rings.
        assertEquals(listOf(9_001L), Reminders.takeDue(at + 3_600_000))
        assertEquals(emptyList<Long>(), Reminders.takeDue(at + 7_200_000))
    }

    @Test
    fun doneMovedAndPastRemindersDontRing() {
        val t = task(9_003, 600)
        val at = reminderAt(t)!!
        Reminders.schedule(t, 0)
        Reminders.schedule(t.copy(done = true), 0)
        assertEquals(emptyList<Long>(), Reminders.takeDue(at))
        Reminders.schedule(t, 0)
        Reminders.schedule(t.copy(dueMinute = 660), 0)
        assertEquals(emptyList<Long>(), Reminders.takeDue(at))
        assertEquals(listOf(9_003L), Reminders.takeDue(at + 3_600_000))
        Reminders.schedule(t, at)
        assertEquals(emptyList<Long>(), Reminders.takeDue(at))
    }

    @Test
    fun snoozeRingsTenMinutesLater() {
        Reminders.snooze(9_004, now = 1_000)
        assertEquals(emptyList<Long>(), Reminders.takeDue(600_999))
        assertEquals(listOf(9_004L), Reminders.takeDue(601_000))
    }
}
