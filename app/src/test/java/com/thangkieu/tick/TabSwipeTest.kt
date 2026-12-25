package com.thangkieu.tick

import com.thangkieu.tick.ui.Filter
import com.thangkieu.tick.ui.tabBeside
import com.thangkieu.tick.ui.tabSwipeEnd
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TabSwipeTest {
    private fun end(offset: Float, velocity: Float = 0f) = tabSwipeEnd(offset, velocity, width = 400f, flick = 500f)

    @Test fun aLongOrFastSwipeChangesTab() {
        assertEquals(1, end(-150f))
        assertEquals(-1, end(150f))
        assertEquals(1, end(-30f, velocity = -900f))
        assertEquals(-1, end(30f, velocity = 900f))
    }

    @Test fun aShortSwipeOrOneTurnedBackStays() {
        assertEquals(0, end(0f))
        assertEquals(0, end(-60f))
        assertEquals(0, end(60f))
        assertEquals(0, end(-200f, velocity = 900f))
        assertEquals(0, end(200f, velocity = -900f))
    }

    @Test fun tabsFollowTheBarAndStopAtItsEnds() {
        assertNull(tabBeside(Filter.Today, -1))
        assertEquals(Filter.Upcoming, tabBeside(Filter.Today, 1))
        assertEquals(Filter.Today, tabBeside(Filter.Upcoming, -1))
        assertEquals(Filter.All, tabBeside(Filter.Upcoming, 1))
        assertEquals(Filter.Upcoming, tabBeside(Filter.All, -1))
        assertNull(tabBeside(Filter.All, 1))
    }

    @Test fun aSingleListOnlyGoesBackToTheLists() {
        assertEquals(Filter.All, tabBeside(Filter.InList(7), -1))
        assertNull(tabBeside(Filter.InList(7), 1))
    }
}
