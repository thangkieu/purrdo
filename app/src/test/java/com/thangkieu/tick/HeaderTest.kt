package com.thangkieu.tick

import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.ui.nextUp
import com.thangkieu.tick.ui.readingLine
import com.thangkieu.tick.ui.stripDays
import com.thangkieu.tick.ui.waitText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class HeaderTest {
    private val today = LocalDate.of(2026, 12, 24)
    private val d = today.toEpochDay()
    private fun t(id: Long, day: Long?, minute: Int? = null) = TaskEntity(id = id, title = "t$id", dueDate = day, dueMinute = minute)

    @Test fun stripShowsTheWeekThenBusyDays() {
        assertEquals((d + 1..d + 7).toList() + listOf(d + 12, d + 40), stripDays(listOf(d + 40, d + 2, d + 12, d + 12), d))
    }

    @Test fun readingLineStaysUpUntilTheEndComesClose() {
        assertEquals(16f, readingLine(600f, above = null, below = null, start = 16f), 0.01f)
        assertEquals(16f, readingLine(600f, above = null, below = 900f, start = 16f), 0.01f)
        assertEquals(600f, readingLine(600f, above = null, below = 0f, start = 16f), 0.01f)
        // A short list: at the top it reads from the top, at the end from the bottom.
        assertEquals(16f, readingLine(600f, above = 0f, below = 100f, start = 16f), 0.01f)
        assertEquals(600f, readingLine(600f, above = 100f, below = 0f, start = 16f), 0.01f)
        assertEquals(16f, readingLine(600f, above = 0f, below = 0f, start = 16f), 0.01f)
    }

    @Test fun nextUpIsTheNextTimedTaskThenTheFirstWaiting() {
        val late = t(1, d - 1)
        val past = t(2, d, 480)
        val soon = t(3, d, 660)
        assertEquals(3L, nextUp(listOf(late, past, t(4, d, 1080), soon), today, 580)?.task?.id)
        assertEquals("in 1 h 20 min", nextUp(listOf(soon), today, 580)?.under)
        assertEquals("yesterday", nextUp(listOf(late, past), today, 580)?.under)
        assertNull(nextUp(emptyList(), today, 580))
    }

    @Test fun waitingTimeReadsNaturally() {
        assertEquals("now", waitText(0))
        assertEquals("in 45 min", waitText(45))
        assertEquals("in 2 h", waitText(120))
        assertEquals("late", waitText(-5))
    }
}
