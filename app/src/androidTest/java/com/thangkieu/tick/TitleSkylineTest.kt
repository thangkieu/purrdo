package com.thangkieu.tick

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.tick.ui.textSkyline
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the emulator: the title's snow has to follow the real letter tops, not one flat line. */
@RunWith(AndroidJUnit4::class)
class TitleSkylineTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val measurer = TextMeasurer(createFontFamilyResolver(ctx), Density(ctx), LayoutDirection.Ltr)
    private val style = TextStyle(
        fontSize = 36.sp, fontWeight = FontWeight.Bold,
        shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 18f)
    )

    @Test
    fun followsTheTopsOfTheLetters() {
        val layout = measurer.measure("Today", style)
        val sky = textSkyline(layout)
        assertNotNull(sky)
        val tops = sky!!.filter { !it.isNaN() }
        val h = layout.size.height
        assertTrue("found letters in ${tops.size} of ${sky.size} columns", tops.size > sky.size / 3)
        // The letters start below the line's top (the old code read the line's box: all zeros).
        assertTrue("highest letter top ${tops.min()} of $h", tops.min() > h * 0.05f)
        // The T and the d reach much higher than the o, a and y.
        assertTrue("tops range ${tops.min()}..${tops.max()} of $h", tops.max() - tops.min() > h * 0.15f)
    }

    @Test
    fun tallLettersAreHigherThanShortOnes() {
        val layout = measurer.measure("Today", style)
        val sky = textSkyline(layout)!!
        val w = sky.size
        val tBar = sky.slice(0 until w / 5).filter { !it.isNaN() }.min()   // the T
        val o = sky.slice(w / 4 until w * 2 / 5).filter { !it.isNaN() }.min() // the o
        assertTrue("T top $tBar should be above o top $o", tBar < o - 3)
    }
}
