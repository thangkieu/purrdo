package com.thangkieu.tick

import com.thangkieu.tick.ui.ListIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListIconTest {
    @Test
    fun everyIconHasItsOwnKeyAndAReadablePath() {
        assertEquals(ListIcon.entries.size, ListIcon.entries.map { it.key }.toSet().size)
        ListIcon.entries.forEach { assertEquals(it, ListIcon.from(it.key)); assertTrue(it.image.root.size > 0) }
    }

    @Test
    fun anUnknownOrMissingIconFallsBackToTheDot() {
        assertNull(ListIcon.from(null))
        assertNull(ListIcon.from("from_a_newer_version"))
    }
}
