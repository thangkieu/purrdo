package com.thangkieu.tick

import com.thangkieu.tick.data.PhotoChange
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.data.Photos
import com.thangkieu.tick.data.RemovedPhoto
import com.thangkieu.tick.ui.dragPhoto
import com.thangkieu.tick.ui.framePhoto
import com.thangkieu.tick.ui.seedFromPixels
import com.thangkieu.tick.ui.shadeNeeded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class PhotosTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private fun at(h: Int, m: Int, day: Int = 24) = LocalDateTime.of(2026, 12, day, h, m).atZone(zone).toInstant().toEpochMilli()
    private val list = listOf(PhotoRef("a"), PhotoRef("b", 1.5f, 0.2f, 0.9f), PhotoRef("c"))

    @Test fun savedListReadsBackTheSame() {
        assertEquals(list, Photos.decode(Photos.encode(list)))
        assertEquals(emptyList<PhotoRef>(), Photos.decode(Photos.encode(emptyList())))
        assertEquals(listOf(PhotoRef("a")), Photos.decode("a,1.0,0.5,0.4;broken;b,x,0,0"))
    }

    @Test fun nextGoesRound() {
        assertEquals("b", Photos.next(list, "a")?.id)
        assertEquals("a", Photos.next(list, "c")?.id)
        assertEquals("a", Photos.next(list, "gone")?.id)
        assertNull(Photos.next(emptyList(), "a"))
    }

    @Test fun aNewOrderKeepsEveryPhoto() {
        assertEquals(listOf("c", "a", "b"), Photos.reorder(list, listOf("c", "a", "b")).map { it.id })
        // One added meanwhile isn't in the order you dragged, and goes last.
        assertEquals(listOf("c", "b", "a"), Photos.reorder(list, listOf("c", "b", "gone")).map { it.id })
    }

    @Test fun undoPutsAPhotoBackWhereItWas() {
        val removed = RemovedPhoto(list[1], 1, shown = true)
        assertEquals(list, Photos.putBack(listOf(list[0], list[2]), removed))
        assertEquals(listOf(list[1]), Photos.putBack(emptyList(), removed))
        assertEquals(list, Photos.putBack(list, removed))
    }

    @Test fun changesWhenDue() {
        fun due(mode: PhotoChange, from: Long, now: Long, opened: Boolean = false) = Photos.isDue(mode, from, now, opened, zone)
        assertFalse(due(PhotoChange.Off, 0, at(9, 0), opened = true))
        assertTrue(due(PhotoChange.Open, at(9, 0), at(9, 1), opened = true))
        assertFalse(due(PhotoChange.Open, at(9, 0), at(23, 0)))
        assertFalse(due(PhotoChange.Hour, at(9, 0), at(9, 59)))
        assertTrue(due(PhotoChange.Hour, at(9, 0), at(10, 0)))
        // Midnight in your own time zone, not 24 hours.
        assertFalse(due(PhotoChange.Day, at(0, 5), at(23, 55)))
        assertTrue(due(PhotoChange.Day, at(23, 55), at(0, 5, day = 25)))
    }

    @Test fun photoAlwaysFillsTheHeader() {
        for (x in listOf(0f, 0.5f, 1f)) for (y in listOf(0f, 0.4f, 1f)) for (z in listOf(1f, 2.5f)) {
            val f = framePhoto(900, 1700, 390f, 370f, z, x, y)
            assertTrue(f.left <= 0f && f.top <= 0f)
            assertTrue(f.left + f.width >= 389.9f && f.top + f.height >= 369.9f)
        }
    }

    @Test fun draggingMovesThePhotoAndStopsAtItsEdge() {
        val start = PhotoRef("a", y = 0.5f)
        val before = framePhoto(900, 1700, 390f, 370f, 1f, start.x, start.y)
        val moved = dragPhoto(start, 900, 1700, 390f, 370f, 0f, 30f, 1f)
        assertEquals(before.top + 30f, framePhoto(900, 1700, 390f, 370f, 1f, moved.x, moved.y).top, 0.1f)
        val far = dragPhoto(moved, 900, 1700, 390f, 370f, 0f, 5000f, 1f)
        assertEquals(0f, framePhoto(900, 1700, 390f, 370f, 1f, far.x, far.y).top, 0.1f)
        // Coming back from the edge starts at once.
        val back = dragPhoto(far, 900, 1700, 390f, 370f, 0f, -10f, 1f)
        assertEquals(-10f, framePhoto(900, 1700, 390f, 370f, 1f, back.x, back.y).top, 0.1f)
    }

    @Test fun paleAndDarkPhotosGetTheShadeTheyNeed() {
        val white = IntArray(676) { 0xFFFFFFFF.toInt() }
        val black = IntArray(676) { 0xFF000000.toInt() }
        assertEquals(0.5f, shadeNeeded(black), 0.001f)
        assertTrue(shadeNeeded(white) > 0.6f)
    }

    @Test fun appColourFollowsThePhoto() {
        val blue = seedFromPixels(IntArray(676) { 0xFF1E90FF.toInt() })
        assertTrue((blue and 0xFF) > ((blue shr 16) and 0xFF))
        val orange = seedFromPixels(IntArray(676) { 0xFFE08030.toInt() })
        assertTrue(((orange shr 16) and 0xFF) > (orange and 0xFF))
    }
}
