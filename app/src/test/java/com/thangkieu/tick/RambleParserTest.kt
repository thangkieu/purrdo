package com.thangkieu.tick

import com.thangkieu.tick.ai.RambleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class RambleParserTest {
    // A Tuesday.
    private val today = LocalDate.of(2026, 12, 15)
    private val lists = listOf("Personal", "Work", "Groceries")

    @Test
    fun splitsOnCommasThenAndVerbs() {
        val got = RambleParser.parse("buy milk and call dad, then book dentist", today, lists)
        assertEquals(listOf("Buy milk", "Call dad", "Book dentist"), got.map { it.title })
    }

    @Test
    fun keepsAndInsideATask() {
        val got = RambleParser.parse("pick up eggs and rice", today, lists)
        assertEquals(1, got.size)
        assertEquals("Pick up eggs and rice", got[0].title)
        assertEquals("Groceries", got[0].listName)
    }

    @Test
    fun readsTomorrowAndTime() {
        val got = RambleParser.parse("I need to call the bank tomorrow at 3pm", today, lists).single()
        assertEquals("Call the bank", got.title)
        assertEquals(today.plusDays(1), got.dueDate)
        assertEquals(15 * 60, got.dueMinute)
    }

    @Test
    fun timeAloneMeansToday() {
        val got = RambleParser.parse("send the report by 5:30 pm", today, lists).single()
        assertEquals(today, got.dueDate)
        assertEquals(17 * 60 + 30, got.dueMinute)
        assertEquals("Work", got.listName)
    }

    @Test
    fun weekdayMeansTheNextOne() {
        val friday = RambleParser.parse("pay rent on friday", today, lists).single()
        assertEquals(LocalDate.of(2026, 12, 18), friday.dueDate)
        val tuesday = RambleParser.parse("water the plants tuesday", today, lists).single()
        assertEquals(LocalDate.of(2026, 12, 22), tuesday.dueDate)
    }

    @Test
    fun pastWeekdayIsNotADueDate() {
        val got = RambleParser.parse("reply to the email from monday", today, lists).single()
        assertNull(got.dueDate)
    }

    @Test
    fun dropsFillerOnlyClauses() {
        val got = RambleParser.parse("okay so um. remember to renew passport. yeah", today, lists)
        assertEquals(listOf("Renew passport"), got.map { it.title })
    }

    @Test
    fun readsModelLines() {
        val out = """
            Call the bank | 2026-12-16 | 15:00 | Personal
            - Buy eggs | none | none | groceries
            title | date | time | list
            Nonsense line
        """.trimIndent()
        val got = RambleParser.parseModelLines(out, lists)
        assertEquals(2, got.size)
        assertEquals(LocalDate.of(2026, 12, 16), got[0].dueDate)
        assertEquals(15 * 60, got[0].dueMinute)
        assertEquals("Buy eggs", got[1].title)
        assertNull(got[1].dueDate)
        assertEquals("Groceries", got[1].listName)
    }

    @Test
    fun readsOneTypedTask() {
        val got = RambleParser.parseOne("call mum tomorrow 6pm", today, lists)!!
        assertEquals("Call mum", got.title)
        assertEquals(today.plusDays(1), got.dueDate)
        assertEquals(18 * 60, got.dueMinute)
        val plain = RambleParser.parseOne("water plants", today, lists)!!
        assertNull(plain.dueDate)
        assertNull(plain.dueMinute)
        assertNull(RambleParser.parseOne("   ", today, lists))
    }

    @Test
    fun takesListNameOutOfTitle() {
        val got = RambleParser.parseOne("Call mum tomorrow at 6pm in personal", today, lists)!!
        assertEquals("Call mum", got.title)
        assertEquals("Personal", got.listName)
        assertEquals(18 * 60, got.dueMinute)
        val work = RambleParser.parseOne("send slides to the work list", today, lists)!!
        assertEquals("Send slides", work.title)
        assertEquals("Work", work.listName)
    }

    @Test
    fun splitsSpokenItemsWithTheirOwnTimes() {
        for (said in listOf(
            "meet friend at 7pm, bible party at 5pm",
            "meet friend at 7pm bible party at 5pm",
            "meet friend at 7pm and bible party at 5pm",
        )) {
            val got = RambleParser.parse(said, today, lists)
            assertEquals(said, listOf("Meet friend", "Bible party"), got.map { it.title })
            assertEquals(said, listOf(19 * 60, 17 * 60), got.map { it.dueMinute })
        }
    }

    @Test
    fun keepsTheDayWithItsTask() {
        val got = RambleParser.parse("call the bank at 3pm tomorrow then buy eggs", today, lists)
        assertEquals(listOf("Call the bank", "Buy eggs"), got.map { it.title })
        assertEquals(today.plusDays(1), got[0].dueDate)
        assertEquals(15 * 60, got[0].dueMinute)
    }

    @Test
    fun readsPriorityWords() {
        val high = RambleParser.parseOne("pay rent tomorrow high priority", today, lists)!!
        assertEquals("Pay rent", high.title)
        assertEquals(3, high.priority)
        assertEquals(today.plusDays(1), high.dueDate)
        assertEquals(1, RambleParser.parseOne("water plants low priority", today, lists)!!.priority)
        assertEquals(2, RambleParser.parseOne("book dentist medium priority", today, lists)!!.priority)
        val urgent = RambleParser.parseOne("call the bank urgent", today, lists)!!
        assertEquals("Call the bank", urgent.title)
        assertEquals(3, urgent.priority)
        assertEquals(3, RambleParser.parseOne("Urgent: renew passport", today, lists)!!.priority)
    }

    @Test
    fun keepsImportantInsideATitle() {
        val got = RambleParser.parseOne("send important email to Sam", today, lists)!!
        assertEquals("Send important email to Sam", got.title)
        assertEquals(0, got.priority)
    }
}
