package com.thangkieu.tick

import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.ui.Filter
import com.thangkieu.tick.ui.maxPhotoShift
import com.thangkieu.tick.ui.visibleTasks
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeViewsTest {
    private val today = LocalDate.of(2026, 6, 12)
    private val day = today.toEpochDay()
    private val tasks = listOf(
        TaskEntity(1, "Overdue", dueDate = day - 1),
        TaskEntity(2, "Today", dueDate = day, listId = 5),
        TaskEntity(3, "Later", dueDate = day + 1, listId = 5),
        TaskEntity(4, "Someday"),
        TaskEntity(5, "Finished", dueDate = day, done = true,
            doneAt = today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()),
    )

    @Test
    fun homeViewsSeparateOpenAndCompletedTasks() {
        fun open(filter: Filter) = visibleTasks(tasks, filter, today).first.map { it.id }.toSet()
        assertEquals(setOf(1L, 2L), open(Filter.Today))
        assertEquals(setOf(3L), open(Filter.Upcoming))
        assertEquals(setOf(1L, 2L, 3L, 4L), open(Filter.All))
        assertEquals(setOf(2L, 3L), open(Filter.InList(5)))
        assertEquals(listOf(tasks.last()), visibleTasks(tasks, Filter.Today, today).second)
    }

    @Test
    fun coverPanIsLimitedToTheZoomedImage() {
        assertEquals(0f, maxPhotoShift(1f), 0f)
        assertEquals(.25f, maxPhotoShift(1.5f), 0f)
        assertEquals(1.5f, maxPhotoShift(4f), 0f)
    }
}
