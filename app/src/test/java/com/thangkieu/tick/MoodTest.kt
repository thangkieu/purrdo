package com.thangkieu.tick

import com.thangkieu.tick.data.SortMode
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.ui.Mood
import com.thangkieu.tick.ui.dayMoods
import com.thangkieu.tick.ui.monthWeeks
import com.thangkieu.tick.ui.moodOf
import com.thangkieu.tick.ui.nextWeekend
import com.thangkieu.tick.ui.tasksOn
import com.thangkieu.tick.ui.upcomingLine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoodTest {
    private val today = LocalDate.of(2026, 12, 22) // a Tuesday
    private val t = today.toEpochDay()
    private val noon = 12 * 60
    private fun doneOn(id: Long, day: LocalDate, due: Long?) = TaskEntity(
        id, "Done $id", dueDate = due, done = true,
        doneAt = day.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
    )

    @Test
    fun eachStateHasItsMood() {
        assertEquals(Mood.Overdue, moodOf(TaskEntity(1, "a", dueDate = t - 1), today, noon))
        assertEquals(Mood.Overdue, moodOf(TaskEntity(1, "a", dueDate = t, dueMinute = noon - 1), today, noon))
        assertEquals(Mood.Today, moodOf(TaskEntity(1, "a", dueDate = t, dueMinute = noon + 1), today, noon))
        assertEquals(Mood.Soon, moodOf(TaskEntity(1, "a", dueDate = t + 1), today, noon))
        assertEquals(Mood.Someday, moodOf(TaskEntity(1, "a"), today, noon))
        assertEquals(Mood.Done, moodOf(doneOn(1, today, t - 5), today, noon))
    }

    @Test
    fun calendarShowsTheMostPressingMoodAndDoneTasksOnTheDayTheyWereTicked() {
        val tasks = listOf(
            TaskEntity(1, "late", dueDate = t - 2),
            doneOn(2, today.minusDays(2), t - 9),
            doneOn(3, today.minusDays(1), t + 4),
            TaskEntity(4, "ahead", dueDate = t + 1),
            TaskEntity(5, "someday"),
        )
        assertEquals(mapOf(t - 2 to Mood.Overdue, t - 1 to Mood.Done, t + 1 to Mood.Soon), dayMoods(tasks, today, noon))
        val (open, done) = tasksOn(tasks, today.minusDays(2), SortMode.DatePriority)
        assertEquals(listOf(1L), open.map { it.id })
        assertEquals(listOf(2L), done.map { it.id })
    }

    @Test
    fun weekendIsTheComingSaturday() {
        assertEquals(LocalDate.of(2026, 12, 26), nextWeekend(today))
        assertEquals(LocalDate.of(2027, 1, 2), nextWeekend(LocalDate.of(2026, 12, 26)))
        assertEquals(LocalDate.of(2027, 1, 2), nextWeekend(LocalDate.of(2026, 12, 27)))
    }

    @Test
    fun monthStartsOnTheRightWeekday() {
        val sunday = monthWeeks(YearMonth.of(2026, 12), DayOfWeek.SUNDAY)
        assertEquals(5, sunday.size)
        assertNull(sunday[0][1])
        assertEquals(LocalDate.of(2026, 12, 1), sunday[0][2])
        assertEquals(LocalDate.of(2026, 12, 1), monthWeeks(YearMonth.of(2026, 12), DayOfWeek.MONDAY)[0][1])
        assertEquals(true, sunday.all { it.size == 7 })
    }

    @Test
    fun upcomingLineReadsNaturally() {
        assertEquals("Nothing planned ahead yet.", upcomingLine(listOf(TaskEntity(1, "a", dueDate = t)), today))
        assertEquals("1 task coming up, tomorrow.", upcomingLine(listOf(TaskEntity(1, "a", dueDate = t + 1)), today))
    }
}
