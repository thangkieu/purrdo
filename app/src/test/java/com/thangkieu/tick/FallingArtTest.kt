package com.thangkieu.tick

import com.thangkieu.tick.data.FallingEffect
import com.thangkieu.tick.ui.ROCK_DEGREES
import com.thangkieu.tick.ui.art
import com.thangkieu.tick.ui.fallingPieces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FallingArtTest {
    @Test
    fun everyEffectHasFivePicturesAndUsesThemAll() {
        for (e in FallingEffect.entries - FallingEffect.Off) {
            val art = e.art!!
            assertEquals(e.name, 5, art.images.distinct().size)
            assertEquals(e.name, 5, art.scale.size)
            assertEquals(e.name, setOf(0, 1, 2, 3, 4), fallingPieces(e).map { it.image }.toSet())
        }
    }

    @Test
    fun offDrawsNothing() = assertTrue(fallingPieces(FallingEffect.Off).isEmpty())

    @Test
    fun lionsAndPacketsStayTheRightWayUp() {
        for (e in listOf(FallingEffect.LionDance, FallingEffect.RedPackets)) {
            for (p in fallingPieces(e)) for (s in 0..600) assertTrue(abs(p.degrees(s * 0.5f, upright = true)) <= ROCK_DEGREES)
        }
    }
}
