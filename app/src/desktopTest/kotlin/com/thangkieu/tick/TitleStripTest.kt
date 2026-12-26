package com.thangkieu.tick

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.thangkieu.tick.platform.DesktopApp
import com.thangkieu.tick.ui.MainViewModel
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** On a Mac the top of the photo moves the window, so holding it there must not also open Your photos. */
class TitleStripTest {
    @get:Rule val folder = TemporaryFolder()

    /** Whether holding the mouse at [y] changes the middle of the window. An open sheet covers it. */
    private fun changedByHoldingAt(y: Float): Boolean {
        val app = DesktopApp(folder.newFolder())
        val vm = MainViewModel(app)
        val window = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        }
        val scene = ImageComposeScene(440, 860, Density(1f)) {
            CompositionLocalProvider(LocalLifecycleOwner provides window) { App(app, vm, titleBar = 28.dp) }
        }
        var time = 0L
        fun settle() = repeat(30) { scene.render(time); time += 50_000_000; Thread.sleep(40) }
        fun look() = Bitmap.makeFromImage(scene.render(time)).getColor(220, 700)
        try {
            settle()
            val before = look()
            scene.sendPointerEvent(PointerEventType.Press, Offset(200f, y))
            settle()
            scene.sendPointerEvent(PointerEventType.Release, Offset(200f, y))
            settle()
            return look() != before
        } finally {
            scene.close()
        }
    }

    @Test
    fun onlyThePhotoBelowTheStripCanBeHeld() {
        assertEquals("the photo", true, changedByHoldingAt(60f))
        assertEquals("the strip", false, changedByHoldingAt(14f))
    }
}
