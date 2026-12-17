package com.thangkieu.tick

import com.thangkieu.tick.ui.TapGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapGuardTest {
    @Test
    fun aQuickSecondTapOnTheSameTaskIsIgnored() {
        val g = TapGuard()
        assertTrue(g.allow(7, 10_000))
        assertFalse(g.allow(7, 10_300))
        assertFalse(g.allow(7, 10_999))
    }

    @Test
    fun aLaterTapCounts() {
        val g = TapGuard()
        assertTrue(g.allow(7, 10_000))
        assertTrue(g.allow(7, 11_000))
    }

    @Test
    fun otherTasksAreNotHeldBack() {
        val g = TapGuard()
        assertTrue(g.allow(7, 10_000))
        assertTrue(g.allow(8, 10_100))
    }
}
