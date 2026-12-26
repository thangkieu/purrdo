package com.thangkieu.tick

import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.Backdrop
import com.thangkieu.tick.data.BackupData
import com.thangkieu.tick.data.BackupFormat
import com.thangkieu.tick.data.BackupPack
import com.thangkieu.tick.data.Covers
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.data.SafetyCopies
import com.thangkieu.tick.data.TaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupPackTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Where one phone keeps its pictures. */
    private inner class Phone(name: String) {
        val dir: File = tmp.newFolder(name)
        val files = BackupPack.CoverFiles({ File(dir, "photos/$it.jpg") }, { File(dir, "videos/$it.mp4") })
        fun photo(id: String, what: String) = files.photo(id).apply { parentFile!!.mkdirs(); writeText(what) }
        fun video(id: String, what: String) = files.video(id).apply { parentFile!!.mkdirs(); writeText(what) }
        fun names() = dir.walkTopDown().filter { it.isFile }.map { it.name }.sorted().toList()
    }

    private val task = TaskEntity(id = 4, title = "Milk", uid = "abc", updatedAt = 12)
    private val refs = listOf(PhotoRef("20", 1.7f, 0.3f, 0.85f), PhotoRef("10"))
    // Lazy, because the folder it is in is only there once a test runs.
    private val old by lazy { Phone("old").apply { photo("20", "still"); video("20", "film"); photo("10", "cat") } }
    private val full = BackupData(
        1, listOf(task), emptyList(), AppSettings(backdrop = Backdrop.Photo, dim = 0.25f), covers = Covers(refs, "10", setOf("20")),
    )

    private fun save(data: BackupData = full, from: Phone = old, videos: Boolean = true) =
        tmp.newFile().also { BackupPack.write(it.outputStream(), data, from.files, videos) }

    @Test fun aNewPhoneGetsEverythingBack() {
        val new = Phone("new")
        val read = BackupPack.read(save(), new.files)!!
        assertEquals(listOf(task), read.tasks)
        assertEquals(0.25f, read.settings!!.dim)
        assertEquals(full.covers, read.covers)
        assertEquals(full.covers, BackupPack.unpack(read, new.files, 99))
        assertEquals("film", new.files.video("20").readText())
        assertEquals("still", new.files.photo("20").readText())
        assertEquals("cat", new.files.photo("10").readText())
    }

    @Test fun aCopyWithoutVideosKeepsTheirStills() {
        val new = Phone("new")
        val pack = save(videos = false)
        val read = BackupPack.read(pack, new.files)!!
        assertEquals(1, read.covers!!.stills)
        assertEquals(refs, BackupPack.unpack(read, new.files, 99)!!.list)
        assertEquals(listOf("10.jpg", "20.jpg"), new.names())
        // On the phone that still has the video, nothing is lost.
        assertEquals(0, BackupPack.read(pack, old.files)!!.covers!!.stills)
    }

    @Test fun picturesAlreadyOnThePhoneStayAsTheyAre() {
        val pack = save()
        old.photo("10", "cat, same id")
        BackupPack.unpack(BackupPack.read(pack, old.files)!!, old.files, 99)
        assertEquals("cat, same id", old.files.photo("10").readText())
    }

    @Test fun theFirstPhotoOfOldVersionsDoesNotTakeAnothersPlace() {
        val from = Phone("from").apply { photo("0", "dog") }
        val pack = save(full.copy(covers = Covers(listOf(PhotoRef("0", 2f)), "0")), from)
        val other = Phone("other").apply { photo("0", "bird") }
        val got = BackupPack.unpack(BackupPack.read(pack, other.files)!!, other.files, 99)!!
        assertEquals(Covers(listOf(PhotoRef("99", 2f)), "99"), got)
        assertEquals("bird", other.files.photo("0").readText())
        assertEquals("dog", other.files.photo("99").readText())
        // The same picture keeps its id.
        assertEquals("0", BackupPack.unpack(BackupPack.read(pack, from.files)!!, from.files, 99)!!.shown)
    }

    @Test fun aPictureThatWasGoneIsLeftOut() {
        old.files.photo("10").delete()
        val new = Phone("new")
        assertEquals(listOf(refs[0]), BackupPack.unpack(BackupPack.read(save(), new.files)!!, new.files, 99)!!.list)
    }

    @Test fun aRestoreThatFailsLeavesNothingBehind() {
        val new = Phone("new")
        val read = BackupPack.read(save(), new.files)!!
        // The second picture can't be written.
        File(new.dir, "photos/10.jpg.part").mkdirs()
        assertThrows(Exception::class.java) { BackupPack.unpack(read, new.files, 99) }
        assertEquals(emptyList<String>(), new.names())
    }

    @Test fun oldBackupsStillOpenAndSayNothingAboutPhotos() {
        val f = tmp.newFile().apply { writeText("""{"app":"Purrdo","format":1,"savedAt":1,"lists":[],"tasks":[{"id":4,"title":"Milk","createdAt":50}],"settings":{"backdrop":"Photo"}}""") }
        val read = BackupPack.read(f, old.files)!!
        assertEquals("Milk", read.tasks.single().title)
        assertNull(read.covers)
        assertNull(BackupPack.unpack(read, old.files, 99))
    }

    @Test fun otherFilesAreNotBackups() {
        assertNull(BackupPack.read(tmp.newFile().apply { writeText("PK but not a zip") }, old.files))
        assertNull(BackupPack.read(tmp.newFile().apply { writeText("hello") }, old.files))
        assertNull(BackupPack.read(tmp.newFile(), old.files))
        assertTrue(BackupFormat.isBackup("purrdo-backup-2026-12-16-0912.json"))
        assertTrue(BackupFormat.isBackup(BackupFormat.fileName(0)))
        assertFalse(BackupFormat.isBackup("purrdo-sync-1234.json"))
    }

    @Test fun idsThatAreNotPurrdosNeverBecomeFiles() {
        val bad = full.copy(covers = Covers(listOf(PhotoRef("../../evil"), PhotoRef("10", 900f, -3f, 0.5f)), null))
        assertEquals(listOf(PhotoRef("10", 4f, 0f, 0.5f)), BackupFormat.fromJson(BackupFormat.toJson(bad))!!.covers!!.list)
    }

    @Test
    fun theLastFiveSafetyCopiesAreKeptAndTheOldOneStillCounts() {
        val folder = tmp.newFolder()
        File(folder, "before-restore.json").writeText("old")
        File(folder, "settings.json").writeText("not a copy")
        val copies = SafetyCopies(folder)
        assertEquals("old", copies.newest()?.readText())
        // Two in the same moment, or after the clock went back, still keep their order.
        for ((text, at) in listOf("a" to 10L, "b" to 10L, "c" to 5L)) copies.add(text, at)
        assertEquals(listOf("old", "a", "b", "c"), copies.all().map { it.readText() })
        for (n in 1..3) copies.add("$n", 100L + n)
        assertEquals(listOf("b", "c", "1", "2", "3"), copies.all().map { it.readText() })
        assertEquals(6, folder.list()!!.size)
    }
}
