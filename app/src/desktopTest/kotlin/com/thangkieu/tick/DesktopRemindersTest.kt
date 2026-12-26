package com.thangkieu.tick

import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.platform.DesktopApp
import com.thangkieu.tick.reminders.Reminders
import com.thangkieu.tick.reminders.WakeUps
import com.thangkieu.tick.reminders.reminderAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.xml.parsers.DocumentBuilderFactory

/** The Mac keeps its own list of what rings when. */
class DesktopRemindersTest {
    @get:Rule val temp = TemporaryFolder()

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

    @Test
    fun whatWaitedComesBackAfterQuitting() {
        val now = 100 * 3_600_000L
        val saved = mapOf(9_010L to now - 60_000, 9_011L to now + 60_000, 9_012L to now - 30 * 3_600_000L)
        Reminders.bringBack(saved, forReminder = false, now)
        assertEquals(listOf(9_011L), Reminders.takeDue(now + 60_000))
        // Opened by the Mac: what just came due rings, what is more than a day old doesn't.
        Reminders.bringBack(saved, forReminder = true, now)
        assertEquals(listOf(9_010L), Reminders.takeDue(now))
        Reminders.takeDue(now + 60_000)
    }

    @Test
    fun waitingRemindersAreWrittenDown() {
        val app = DesktopApp(temp.newFolder())
        assertEquals(emptyMap<Long, Long>(), WakeUps.read(app))
        WakeUps.keep(app, mapOf(1L to 10L, 2L to 20L), on = false)
        assertEquals(mapOf(1L to 10L, 2L to 20L), WakeUps.read(app))
        WakeUps.keep(app, emptyMap(), on = false)
        assertEquals(emptyMap<Long, Long>(), WakeUps.read(app))
    }

    @Test
    fun theMacIsAskedForTheRightMinutes() {
        val zone = ZoneId.of("Asia/Singapore")
        val nine = LocalDateTime.of(2027, 1, 5, 9, 0)
        val at = nine.atZone(zone).toInstant().toEpochMilli()
        val year = 365L * 24 * 3_600_000
        assertEquals(listOf(nine, nine.plusMinutes(1)), WakeUps.minutes(listOf(at + 1_000, at, at, at - 7_200_000, at + year), at - 3_600_000, zone))
        val text = WakeUps.agentText("/Applications/Tom & Co/Purrdo.app", listOf(nine))
        val plist = DocumentBuilderFactory.newInstance()
            .apply { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            .newDocumentBuilder().parse(text.byteInputStream())
        assertEquals("/Applications/Tom & Co/Purrdo.app", plist.getElementsByTagName("string").item(4).textContent)
        assertEquals(listOf("1", "5", "9", "0"), plist.getElementsByTagName("integer").let { n -> (0 until n.length).map { n.item(it).textContent } })
    }

    @Test
    fun onlyAnInstalledAppIsOpenedAgain() {
        assertEquals("/Applications/Purrdo.app", WakeUps.appIn("/Applications/Purrdo.app/Contents/MacOS/Purrdo")?.path)
        assertNull(WakeUps.appIn("/Volumes/Purrdo/Purrdo.app/Contents/MacOS/Purrdo"))
        assertNull(WakeUps.appIn("/private/var/folders/x/T/AppTranslocation/1/d/Purrdo.app/Contents/MacOS/Purrdo"))
        assertNull(WakeUps.appIn("/opt/purrdo/bin/Purrdo"))
    }
}
