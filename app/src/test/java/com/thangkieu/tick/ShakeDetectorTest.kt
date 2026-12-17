package com.thangkieu.tick

import com.thangkieu.tick.ui.ShakeDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShakeDetectorTest {
    private val g = 9.80665f

    @Test fun phoneLyingStillIsNotAShake() {
        val d = ShakeDetector()
        for (t in 0L..2000L step 20L) assertFalse(d.onSample(0f, 0f, g, t))
    }

    @Test fun oneBumpIsNotAShake() {
        val d = ShakeDetector()
        // A single jolt lasting a few samples.
        assertFalse(d.onSample(3f * g, 0f, 0f, 1000L))
        assertFalse(d.onSample(3f * g, 0f, 0f, 1020L))
        assertFalse(d.onSample(3f * g, 0f, 0f, 1040L))
        assertFalse(d.onSample(0f, 0f, g, 1700L))
    }

    @Test fun backAndForthIsAShake() {
        val d = ShakeDetector()
        assertFalse(d.onSample(3f * g, 0f, 0f, 1000L))
        assertTrue(d.onSample(-3f * g, 0f, 0f, 1200L))
    }

    @Test fun joltsTooFarApartAreNotAShake() {
        val d = ShakeDetector()
        assertFalse(d.onSample(3f * g, 0f, 0f, 1000L))
        assertFalse(d.onSample(3f * g, 0f, 0f, 1800L))
    }

    @Test fun restsAfterAShake() {
        val d = ShakeDetector()
        d.onSample(3f * g, 0f, 0f, 1000L)
        assertTrue(d.onSample(3f * g, 0f, 0f, 1200L))
        var again = 0
        for (t in 1300L..2100L step 150L) if (d.onSample(3f * g, 0f, 0f, t)) again++
        assertEquals(0, again)
        d.onSample(3f * g, 0f, 0f, 2400L)
        assertTrue(d.onSample(3f * g, 0f, 0f, 2600L))
    }
}
