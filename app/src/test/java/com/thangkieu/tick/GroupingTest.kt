package com.thangkieu.tick

import com.thangkieu.tick.data.SortMode
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.ui.GroupKind
import com.thangkieu.tick.ui.groupOpen
import com.thangkieu.tick.ui.sortOpen
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class GroupingTest {
    private val today = LocalDate.of(2026, 12, 16)
    private val t = today.toEpochDay()
    private var n = 0L
    private fun task(title: String, day: Long?, minute: Int? = null, priority: Int = 0) =
        TaskEntity(id = ++n, title = title, dueDate = day, dueMinute = minute, priority = priority, createdAt = n)

    private val tasks = listOf(
        task("late low", t - 2, priority = 1),
        task("today 9 low", t, 9 * 60, 1),
        task("today 17 high", t, 17 * 60, 3),
        task("today untimed", t),
        task("today untimed medium", t, priority = 2),
        task("tomorrow", t + 1),
        task("no date high", null, priority = 3),
    )

    @Test
    fun dateThenPriorityPutsHighFirstInsideADay() {
        val got = sortOpen(tasks, SortMode.DatePriority).map { it.title }
        assertEquals(listOf("late low", "today 17 high", "today untimed medium", "today 9 low", "today untimed", "tomorrow", "no date high"), got)
    }

    @Test
    fun dateThenTimeIsTheOldOrder() {
        val got = sortOpen(tasks, SortMode.DateTime).map { it.title }
        assertEquals(listOf("late low", "today 9 low", "today 17 high", "today untimed", "today untimed medium", "tomorrow", "no date high"), got)
    }

    @Test
    fun groupsByDayWithOneOverdueHeading() {
        val groups = groupOpen(sortOpen(tasks, SortMode.DatePriority), today, SortMode.DatePriority)
        assertEquals(listOf(GroupKind.Overdue, GroupKind.Today, GroupKind.Day, GroupKind.NoDate), groups.map { it.kind })
        assertEquals(listOf(1, 4, 1, 1), groups.map { it.tasks.size })
        assertEquals("Overdue", groups[0].label)
        assertEquals(true, groups[1].label.startsWith("Today · "))
        assertEquals(true, groups[2].label.startsWith("Tomorrow · "))
    }

    @Test
    fun priorityFirstGroupsByPriority() {
        val groups = groupOpen(sortOpen(tasks, SortMode.PriorityDate), today, SortMode.PriorityDate)
        assertEquals(listOf("High", "Medium", "Low", "No priority"), groups.map { it.label })
        assertEquals(listOf("today 17 high", "no date high"), groups[0].tasks.map { it.title })
    }
}
