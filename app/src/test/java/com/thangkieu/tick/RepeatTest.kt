package com.thangkieu.tick

import com.thangkieu.tick.ai.RambleParser
import com.thangkieu.tick.data.Repeat
import com.thangkieu.tick.data.RepeatUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RepeatTest {
    // A Tuesday.
    private val today = LocalDate.of(2026, 12, 15)
    private val lists = listOf("Personal", "Work", "Groceries")

    @Test
    fun weekdaysSkipTheWeekend() {
        val fri = LocalDate.of(2026, 12, 18)
        val (next, _) = Repeat.Weekdays.advance(fri, fri)!!
        assertEquals(LocalDate.of(2026, 12, 21), next)
    }

    @Test
    fun dailyMovesOneDay() {
        assertEquals(today.plusDays(1), Repeat.Daily.advance(today, today)!!.first)
    }

    @Test
    fun overdueRepeatJumpsPastToday() {
        val due = today.minusDays(10)
        assertEquals(today.plusDays(1), Repeat.Daily.advance(due, today)!!.first)
    }

    @Test
    fun monthlyOnThe31stKeepsTheMonthEnd() {
        val r = Repeat(RepeatUnit.Month)
        val jan31 = LocalDate.of(2027, 1, 31)
        val (feb, r2) = r.advance(jan31, jan31)!!
        assertEquals(LocalDate.of(2027, 2, 28), feb)
        assertEquals(LocalDate.of(2027, 3, 31), r2.advance(feb, feb)!!.first)
        assertEquals(r2, Repeat.decode(r2.encode()))
    }

    @Test
    fun timesLeftEnds() {
        val r = Repeat(RepeatUnit.Day, timesLeft = 2)
        val (next, after) = r.advance(today, today)!!
        assertEquals(today.plusDays(1), next)
        assertNull(after.advance(next, next))
    }

    @Test
    fun untilEnds() {
        val r = Repeat(RepeatUnit.Week, until = today.plusDays(10).toEpochDay())
        assertEquals(today.plusDays(7), r.advance(today, today)!!.first)
        assertNull(r.advance(today.plusDays(7), today.plusDays(7)))
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val r = Repeat(RepeatUnit.Week, every = 2, days = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), timesLeft = 5)
        assertEquals(r, Repeat.decode(r.encode()))
    }

    @Test
    fun parserReadsEveryMonday() {
        val s = RambleParser.parseOne("water plants every monday", today, lists)!!
        assertEquals("Water plants", s.title)
        assertEquals(setOf(DayOfWeek.MONDAY), s.repeat!!.days)
        assertEquals(LocalDate.of(2026, 12, 21), s.dueDate)
    }

    @Test
    fun parserReadsEveryWeekdayAtTime() {
        val s = RambleParser.parseOne("standup every weekday at 9am", today, lists)!!
        assertEquals("Standup", s.title)
        assertEquals(Repeat.Weekdays, s.repeat)
        assertEquals(9 * 60, s.dueMinute)
        assertEquals(today, s.dueDate)
    }

    @Test
    fun parserReadsEvery2Weeks() {
        val s = RambleParser.parseOne("pay rent every 2 weeks", today, lists)!!
        assertEquals("Pay rent", s.title)
        assertEquals(RepeatUnit.Week, s.repeat!!.unit)
        assertEquals(2, s.repeat!!.every)
    }

    @Test
    fun weeklyInsideTitleStays() {
        val s = RambleParser.parseOne("write weekly report", today, lists)!!
        assertEquals("Write weekly report", s.title)
        assertNull(s.repeat)
    }

    @Test
    fun repeatPieceJoinsTaskBefore() {
        val got = RambleParser.parse("water plants, every monday and thursday", today, lists)
        assertEquals(1, got.size)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), got[0].repeat!!.days)
    }

    @Test
    fun parserReadsEverydayAndDaily() {
        val a = RambleParser.parseOne("take vitamins everyday at 8am", today, lists)!!
        assertEquals("Take vitamins", a.title)
        assertEquals(RepeatUnit.Day, a.repeat!!.unit)
        assertEquals(8 * 60, a.dueMinute)
        for (said in listOf("stretch every day", "stretch daily", "stretch every single day")) {
            val s = RambleParser.parseOne(said, today, lists)!!
            assertEquals(said, "Stretch", s.title)
            assertEquals(said, RepeatUnit.Day, s.repeat!!.unit)
        }
    }

    @Test
    fun parserReadsEveryEvening() {
        val s = RambleParser.parseOne("walk the dog every evening", today, lists)!!
        assertEquals("Walk the dog", s.title)
        assertEquals(RepeatUnit.Day, s.repeat!!.unit)
        assertEquals(20 * 60, s.dueMinute)
    }

    @Test
    fun everydayEssentialsIsNotARepeat() {
        val s = RambleParser.parseOne("buy everyday essentials", today, lists)!!
        assertEquals(null, s.repeat)
    }

    @Test
    fun parserSplitsEverydayInARamble() {
        val got = RambleParser.parse("meditate everyday at 7am, call mum on friday", today, lists)
        assertEquals(2, got.size)
        assertEquals(RepeatUnit.Day, got[0].repeat!!.unit)
        assertEquals(null, got[1].repeat)
    }
}
