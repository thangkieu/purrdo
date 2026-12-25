package com.thangkieu.tick

import com.thangkieu.tick.ui.PileShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PileShapeTest {
    private val dp = 2.625f

    /** A flat top 300 px wide with empty space either side. */
    private fun ledge(): FloatArray = FloatArray(400) { if (it in 50 until 350) 20f else Float.NaN }

    @Test
    fun nothingBeforeItStarts() {
        val t = PileShape.snowThickness(ledge(), 0f, 30f, dp, 1, narrow = false)
        assertTrue(t.all { it == 0f })
    }

    @Test
    fun fullLedgeIsThickInTheMiddleAndRoundsOffAtTheEnds() {
        val t = PileShape.snowThickness(ledge(), 1f, 30f, dp, 1, narrow = false)
        val middle = t.slice(150..250).average()
        assertTrue("middle $middle", middle > 10)
        assertTrue("ends thinner", t[54] < middle / 2 && t[345] < middle / 2)
        assertTrue("never taller than the most", t.all { it <= 30f + 0.01f })
        assertTrue("nothing where there's no surface", (0 until 50).all { t[it] == 0f } && (350 until 400).all { t[it] == 0f })
    }

    @Test
    fun steepWallsHoldNoSnow() {
        // A 45 degree slope.
        val sky = FloatArray(200) { it.toFloat() }
        val t = PileShape.snowThickness(sky, 1f, 30f, dp, 3, narrow = false)
        assertTrue(t.all { it == 0f })
    }

    @Test
    fun aNarrowLedgeGetsASmallCap() {
        val sky = FloatArray(100) { if (it in 45 until 55) 10f else Float.NaN }
        val t = PileShape.snowThickness(sky, 1f, 40f, dp, 4, narrow = true)
        assertTrue("max ${t.max()}", t.max() <= 6.5f)
    }

    @Test
    fun startsInPatches() {
        val early = PileShape.snowThickness(ledge(), 0.2f, 30f, dp, 9, narrow = false)
        val covered = early.count { it > 0f }
        assertTrue("some but not all: $covered", covered in 1 until 300)
    }

    @Test
    fun roundedRectTopIsFlatBetweenCorners() {
        val sky = PileShape.roundedRectSkyline(200, 40f)
        assertEquals(0f, sky[100], 0f)
        assertTrue(sky[0] > 25f && sky[199] > 25f)
    }

    @Test
    fun piecesOnlyLieOnFlatParts() {
        val sky = PileShape.roundedRectSkyline(300, 40f)
        val pieces = PileShape.pieces(sky, 6, dp, 2, 4)
        assertEquals(6, pieces.size)
        assertTrue(pieces.all { sky[it.x] < 3f })
    }

    @Test
    fun uprightThingsNeverLieUpsideDown() {
        val sky = ledge()
        val tilts = (0 until 40).flatMap { PileShape.pieces(sky, 6, dp, it, 5) }.map { PileShape.uprightTilt(it.degrees) }
        assertTrue(tilts.all { it in -40f..40f })
    }
}
