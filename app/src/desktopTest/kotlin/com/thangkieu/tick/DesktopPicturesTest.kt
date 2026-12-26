package com.thangkieu.tick

import com.thangkieu.tick.data.FallingEffect
import com.thangkieu.tick.platform.DesktopApp
import com.thangkieu.tick.platform.copyPhoto
import com.thangkieu.tick.platform.loadOwnPicture
import com.thangkieu.tick.platform.part
import com.thangkieu.tick.platform.pictureOf
import com.thangkieu.tick.platform.pixels
import com.thangkieu.tick.platform.readPhoto
import com.thangkieu.tick.platform.scaledTo
import com.thangkieu.tick.ui.art
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class DesktopPicturesTest {
    @get:Rule val temp = TemporaryFolder()

    private val red = 0xFFFF0000.toInt()
    private val blue = 0xFF0000FF.toInt()

    @Test
    fun coloursStayTheRightWayRound() {
        val p = pictureOf(intArrayOf(red, blue, red, blue), 2, 2)
        assertArrayEquals(intArrayOf(red, blue, red, blue), p.pixels())
        assertArrayEquals(intArrayOf(blue, blue), p.part(1, 0, 1, 2).pixels())
        assertArrayEquals(intArrayOf(red), pictureOf(IntArray(16) { red }, 4, 4).scaledTo(1, 1).pixels())
    }

    @Test
    fun aPickedPhotoIsKeptSmaller() {
        val app = DesktopApp(temp.newFolder())
        val big = File(temp.root, "big.png")
        val image = BufferedImage(3000, 1500, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { color = Color.RED; fillRect(0, 0, 3000, 1500) } }
        ImageIO.write(image, "png", big)
        val kept = File(app.folder, "photos/1.jpg")
        assertTrue(copyPhoto(app, big.path, 2048, kept))
        val photo = readPhoto(kept, 1)!!
        assertEquals("2048x1024", "${photo.width}x${photo.height}")
        assertEquals(341, readPhoto(kept, 6)!!.width)
        val middle = photo.part(1000, 500, 1, 1).pixels()[0]
        assertTrue((middle shr 16 and 0xFF) > 240 && (middle and 0xFF) < 15)
    }

    @Test
    fun aFileThatIsNotAPhotoIsRefused() {
        val f = File(temp.root, "broken.jpg").apply { writeText("not a photo") }
        assertFalse(copyPhoto(DesktopApp(temp.newFolder()), f.path, 2048, File(temp.root, "out.jpg")))
    }

    @Test
    fun everyPictureComesWithTheApp() {
        val app = DesktopApp(temp.newFolder())
        for (art in FallingEffect.entries.mapNotNull { it.art }) for (name in art.images + art.icon) assertTrue(name, loadOwnPicture(app, name).width > 0)
        assertTrue(loadOwnPicture(app, "empty_cat").width > 0)
    }
}
