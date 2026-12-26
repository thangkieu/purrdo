package com.thangkieu.tick

import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.TickRepository
import com.thangkieu.tick.reminders.Reminders
import com.thangkieu.tick.ui.BackdropPhoto
import com.thangkieu.tick.ui.CoverVideo
import com.thangkieu.tick.ui.VideoTexture
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs on the emulator, with its real video encoder and player: a picked video becomes a light copy and plays only while you can see it. */
@RunWith(AndroidJUnit4::class)
class CoverVideoTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val ctx = tools.targetContext
    private val repo = TickRepository.get(ctx)
    private val id = "video-test"

    /** One of the test videos, copied to where Purrdo can read it. */
    private fun sample(name: String): String {
        val f = File(ctx.cacheDir, name)
        tools.context.assets.open(name).use { from -> f.outputStream().use { from.copyTo(it) } }
        return Uri.fromFile(f).toString()
    }

    private fun fact(file: File, key: Int): String? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.path)
            return r.extractMetadata(key)
        } finally {
            r.release()
        }
    }

    private fun waitFor(what: String, seconds: Int = 20, ready: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!ready()) {
            assertTrue("Waited too long: $what", System.currentTimeMillis() < end)
            Thread.sleep(100)
        }
    }

    @After
    fun tidy() = runBlocking {
        repo.settingsStore.removePhoto(id)
        BackdropPhoto.delete(ctx, id)
        BackdropPhoto.dropPending(ctx)
    }

    @Test
    fun aLongVideoBecomesShortSmallAndSilent() = runBlocking {
        assertEquals(CoverVideo.Taken.Trimmed, CoverVideo.importPending(ctx, sample("wide.mp4")) {})
        val f = CoverVideo.pendingFile(ctx)
        val millis = fact(f, MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        assertTrue("lasts $millis ms", millis in 29_000..30_500)
        assertNull("has sound", fact(f, MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
        val still = BackdropPhoto.load(BackdropPhoto.pendingFile(ctx))!!
        assertEquals("960x720", "${still.width}x${still.height}")
    }

    @Test
    fun aVideoFilmedUprightStaysUpright() = runBlocking {
        assertEquals(CoverVideo.Taken.Whole, CoverVideo.import(ctx, sample("tall.mp4"), id) {})
        val still = BackdropPhoto.load(BackdropPhoto.file(ctx, id))!!
        assertEquals("360x640", "${still.width}x${still.height}")
    }

    @Test
    fun aFileThatIsNotAVideoIsRefused() = runBlocking {
        val f = File(ctx.cacheDir, "broken.mp4").apply { writeText("not a video") }
        assertEquals(CoverVideo.Taken.Failed, CoverVideo.importPending(ctx, Uri.fromFile(f).toString()) {})
        assertFalse(CoverVideo.pendingFile(ctx).exists())
        assertFalse(BackdropPhoto.pendingFile(ctx).exists())
    }

    private fun find(v: View): VideoTexture? = v as? VideoTexture ?: (v as? ViewGroup)?.children?.firstNotNullOfOrNull { find(it) }

    @Test
    fun itPlaysOnlyWhileYouCanSeeIt() {
        val task = runBlocking {
            assertEquals(CoverVideo.Taken.Whole, CoverVideo.import(ctx, sample("tall.mp4"), id) {})
            repo.settingsStore.addPhotos(listOf(PhotoRef(id)), System.currentTimeMillis())
            repo.add(TaskEntity(title = "Water the plants"))
        }
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            fun <T> look(read: (VideoTexture?) -> T): T {
                var out: Result<T>? = null
                app.onActivity { a -> out = runCatching { read(find(a.window.decorView)) } }
                return out!!.getOrThrow()
            }
            fun picture() = look { it!!.getBitmap(90, 90)!! }

            var opened: Intent? = null
            app.onActivity { opened = it.intent }
            waitFor("the video to show") { look { it?.player?.showing == true && it.player.isPlaying } }
            val first = picture()
            waitFor("the picture to move") { !picture().sameAs(first) }
            Thread.sleep(600)
            tools.uiAutomation.takeScreenshot()?.let { shot ->
                val dir = File(ctx.filesDir, "previews").apply { mkdirs() }
                File(dir, "cover_video.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            // Past its 3 seconds, so it has started over.
            Thread.sleep(3500)
            assertTrue("still playing", look { it!!.player.isPlaying })

            // In the background it lets go of the player, and comes back.
            app.moveToState(Lifecycle.State.CREATED)
            waitFor("the player to be let go") { look { it?.player?.isOpen != true } }
            app.moveToState(Lifecycle.State.RESUMED)
            waitFor("the video to come back") { look { it?.player?.showing == true && it.player.isPlaying } }

            // Under a task's page it rests.
            app.onActivity {
                it.startActivity(Intent(it, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_TASK).putExtra(Reminders.EXTRA_TASK_ID, task))
            }
            waitFor("the video to rest under a task") { look { it != null && it.player.isOpen && !it.player.isPlaying } }
            // ActivityScenario knows the activity by the intent it was opened with, and can't close it with another one.
            app.onActivity { it.intent = opened }
        }
    }
}
