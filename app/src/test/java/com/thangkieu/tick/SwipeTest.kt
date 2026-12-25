package com.thangkieu.tick

import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.PhotoTap
import com.thangkieu.tick.ui.SwipeEnd
import com.thangkieu.tick.ui.swipeEnd
import com.thangkieu.tick.ui.swipeOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeTest {
    private val button = 92f
    private val width = 380f
    private fun end(offset: Float, velocity: Float = 0f) = swipeEnd(offset, velocity, button, width, flick = 500f)

    @Test fun aFullOrFastSwipeLeftOnlyShowsTheButton() {
        for (velocity in listOf(0f, -800f, -9000f)) assertEquals(SwipeEnd.ShowDelete, end(-width, velocity))
        // The row holds back past the button, however far the finger goes.
        assertTrue(swipeOffset(-width, button, width, fromOpen = false) > -width / 2)
    }

    @Test fun aSmallSwipeLeftOrOneTurnedBackCloses() {
        assertEquals(SwipeEnd.Close, end(-30f))
        assertEquals(SwipeEnd.Close, end(-80f, velocity = 900f))
    }

    @Test fun swipingRightFinishes() {
        assertEquals(SwipeEnd.Finish, end(150f))
        assertEquals(SwipeEnd.Finish, end(70f, velocity = 900f))
        assertEquals(SwipeEnd.Close, end(70f))
    }

    @Test fun closingTheButtonCantFinishTheTask() {
        assertEquals(0f, swipeOffset(200f, button, width, fromOpen = true), 0f)
        assertEquals(SwipeEnd.Close, end(0f, velocity = 2000f))
    }

    @Test fun aPhotoTapShowsTheNextPhotoUnlessChosenOtherwise() {
        assertEquals(PhotoTap.Next, PhotoTap.from(null))
        assertEquals(PhotoTap.Next, AppSettings().photoTap)
        PhotoTap.entries.forEach { assertEquals(it, PhotoTap.from(it.name)) }
    }
}
