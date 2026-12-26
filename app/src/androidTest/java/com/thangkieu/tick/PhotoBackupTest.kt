package com.thangkieu.tick

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.tick.data.Backdrop
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.data.PhotoTap
import com.thangkieu.tick.data.TickRepository
import com.thangkieu.tick.ui.BackdropPhoto
import com.thangkieu.tick.ui.CoverVideo
import com.thangkieu.tick.ui.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs on the emulator: your photos and videos go into a backup, come back from it, and can be undone. */
@RunWith(AndroidJUnit4::class)
class PhotoBackupTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = TickRepository.get(ctx).settingsStore
    private val vm = MainViewModel(ctx.applicationContext as Application)
    private val backup = File(ctx.cacheDir, "test-backup.zip")
    private val a = PhotoRef("backup-a", 2f, 0.25f, 0.75f)
    private val b = PhotoRef("backup-b")

    private fun picture(id: String) = BackdropPhoto.file(ctx, id).apply {
        parentFile!!.mkdirs()
        val bmp = Bitmap.createBitmap(60, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
        outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    private fun video(id: String) = CoverVideo.file(ctx, id).apply { parentFile!!.mkdirs(); writeText("film") }

    @After
    fun tidy() = runBlocking {
        listOf(a, b, PhotoRef("backup-c")).forEach { store.removePhoto(it.id); BackdropPhoto.delete(ctx, it.id) }
        store.setPhotoTap(PhotoTap.Next)
        backup.delete()
        Unit
    }

    @Test
    fun photosAndVideosComeBackFromABackupAndTheRestoreCanBeUndone() = runBlocking {
        picture(a.id); picture(b.id); video(b.id)
        store.addPhotos(listOf(a, b), 1)
        store.showPhoto(b.id, 1)
        store.setPhotoTap(PhotoTap.Photos)
        assertTrue(vm.saveBackupTo(Uri.fromFile(backup).toString()))

        // As on a new phone, but with another photo of its own.
        listOf(a, b).forEach { store.removePhoto(it.id); BackdropPhoto.delete(ctx, it.id) }
        picture("backup-c")
        store.addPhotos(listOf(PhotoRef("backup-c")), 1)
        store.setPhotoTap(PhotoTap.Nothing)

        assertTrue(vm.restore(vm.readBackup(Uri.fromFile(backup).toString())!!, fromSafetyCopy = false))
        store.current().let {
            assertEquals(listOf(a, b), it.photos)
            assertEquals(b, it.photo)
            assertEquals(PhotoTap.Photos, it.photoTap)
        }
        assertEquals(60, BackdropPhoto.load(BackdropPhoto.file(ctx, a.id))!!.width)
        assertEquals("film", CoverVideo.file(ctx, b.id).readText())

        assertTrue(vm.restore(vm.readSafetyCopy()!!, fromSafetyCopy = true))
        assertEquals("backup-c", store.current().photo?.id)
        assertEquals(PhotoTap.Nothing, store.current().photoTap)
        assertNull(vm.readSafetyCopy())
    }

    @Test
    fun aRemovedPhotoCanBePutBackInItsPlace() = runBlocking {
        picture(a.id); picture(b.id)
        store.addPhotos(listOf(a, b), 1)
        store.showPhoto(a.id, 1)
        val removed = store.removePhoto(a.id)!!
        assertEquals(b, store.current().photo)
        assertTrue(BackdropPhoto.file(ctx, a.id).exists())
        store.putBackPhoto(removed, 2)
        assertEquals(listOf(a, b), store.current().photos)
        assertEquals(a, store.current().photo)

        // The last one leaves no photo at the top, and Undo turns it back on.
        store.removePhoto(b.id)
        val last = store.removePhoto(a.id)!!
        assertFalse(store.current().backdrop == Backdrop.Photo)
        store.putBackPhoto(last, 3)
        assertEquals(a, store.current().photo)
    }
}
