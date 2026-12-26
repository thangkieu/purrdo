package com.thangkieu.tick

import com.thangkieu.tick.data.BackgroundSync
import com.thangkieu.tick.data.BackupData
import com.thangkieu.tick.data.BackupPack
import com.thangkieu.tick.data.DriveBackup
import com.thangkieu.tick.data.DriveSync
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.TickRepository
import com.thangkieu.tick.platform.DesktopApp
import com.thangkieu.tick.ui.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Backup, restore and sync from start to end, with a few devices sharing one stand-in for Google Drive. */
class DriveTest {
    @get:Rule val temp = TemporaryFolder()

    // The app has one repository. Here each device has its own, put in its place while that device is busy.
    private val theOne = TickRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }
    private var before: Any? = null
    private val devices = mutableListOf<Phone>()

    @Before
    fun start() {
        before = theOne.get(null)
        FakeDrive.clear()
    }

    @After
    fun stop() {
        devices.forEach { BackgroundSync.stop(it.app) }
        theOne.set(null, before)
    }

    private inner class Phone {
        val app = DesktopApp(temp.newFolder())
        val repo: TickRepository
        val vm: MainViewModel

        init {
            theOne.set(null, null)
            repo = TickRepository.get(app)
            vm = MainViewModel(app)
            devices += this
        }

        suspend fun <T> use(work: suspend Phone.() -> T): T {
            theOne.set(null, repo)
            return work()
        }

        suspend fun add(title: String) = repo.add(TaskEntity(title = title))
        suspend fun titles() = repo.allTasks().map { it.title }.sorted()
        suspend fun connect() = use { vm.driveConnect(TOKEN) }
        suspend fun sync() = use { DriveSync.run(app, TOKEN) }
        suspend fun backUp() = use { vm.driveBackupNow(TOKEN, videos = false) }
        suspend fun backups() = use { vm.driveList(TOKEN).getOrThrow() }
        suspend fun lastSynced() = repo.settingsStore.current().driveSyncedAt
        suspend fun copy() = repo.backupData(BackupPack.CoverFiles({ File("none") }, { File("none") }))
    }

    private fun backupOf(title: String) = BackupData(1, listOf(TaskEntity(id = 1, title = title, uid = title, updatedAt = 1)), emptyList(), null)

    @Test
    fun anotherDevicesBackupsNeverPushOutYours() = runBlocking {
        val full = Phone()
        repeat(3) { full.add("Task $it") }
        assertNull(full.backUp())

        val other = Phone()
        other.add("Only one")
        repeat(7) { assertNull(other.backUp()) }

        assertEquals(listOf(1, 1, 1, 1, 1, 3), other.backups().map { it.tasks })
        assertEquals(listOf(true, true, true, true, true, false), other.backups().map { it.here })
        assertEquals(DriveBackup.KEEP, other.repo.settingsStore.current().driveCount)
        assertTrue(other.backups().all { it.device == "Mac" })
    }

    @Test
    fun backupsFromBeforeTheLabelAreLeftAlone() = runBlocking {
        val phone = Phone()
        phone.add("Milk")
        assertNull(phone.backUp())
        FakeDrive.files.values.single { !it.isFolder }.meta.getJSONObject("appProperties").apply { remove("device"); remove("deviceName") }
        repeat(6) { assertNull(phone.backUp()) }
        assertEquals(6, phone.backups().size)
        phone.backups().last().let { assertNull(it.device); assertFalse(it.here) }
    }

    @Test
    fun anEmptyPhoneMakesNoBackupsByItself() = runBlocking {
        val phone = Phone()
        assertNull(phone.connect())
        assertEquals(emptyList<Any>(), phone.backups())
        assertTrue(phone.repo.settingsStore.current().syncOn)
        assertFalse(phone.use { vm.driveWeeklyIfDue() })
        assertEquals(0, phone.repo.settingsStore.current().driveFails)

        val full = Phone()
        full.add("Milk")
        assertNull(full.connect())
        assertEquals(1, full.backups().size)
    }

    @Test
    fun aLongDeviceNameFitsInItsLabel() {
        assertEquals("Thang's phone", DriveBackup.labelFor("Thang's phone"))
        val cats = DriveBackup.labelFor("\uD83D\uDC31".repeat(60))
        assertEquals("\uD83D\uDC31".repeat(25), cats)
    }

    @Test
    fun goingBackTwiceUndoesTwoRestores() = runBlocking {
        val phone = Phone()
        phone.add("Mine")
        phone.use {
            assertTrue(vm.restore(backupOf("Wrong one"), fromSafetyCopy = false))
            assertTrue(vm.restore(backupOf("Another"), fromSafetyCopy = false))
            assertTrue(vm.restore(vm.readSafetyCopy()!!, fromSafetyCopy = true))
            assertEquals(listOf("Wrong one"), titles())
            assertTrue(vm.hasSafetyCopy())
            assertTrue(vm.restore(vm.readSafetyCopy()!!, fromSafetyCopy = true))
            assertEquals(listOf("Mine"), titles())
            assertFalse(vm.hasSafetyCopy())
        }
    }

    @Test
    fun anOldBackupRestoredWithSyncOffCatchesUpOnceSyncIsOn() = runBlocking {
        val a = Phone()
        val b = Phone()
        a.add("Old")
        val backup = a.copy()
        assertNull(a.connect())
        assertNull(b.connect())
        b.use {
            val t = repo.allTasks().single()
            repo.edit(t, t.copy(title = "New"))
            add("Extra")
        }
        assertNull(b.sync())
        assertNull(a.sync())
        assertEquals(listOf("Extra", "New"), a.titles())

        a.repo.settingsStore.setDriveSync(false)
        a.use { repo.replaceWith(backup) }
        assertEquals(listOf("Old"), a.titles())
        assertNull(a.use { vm.driveSyncOn(TOKEN) })
        assertNull(b.sync())
        assertEquals(listOf("Extra", "New"), a.titles())
        assertEquals(a.repo.syncState(), b.repo.syncState())
    }

    @Test
    fun aDamagedSyncFileIsSaidAndPutRightByItsOwnDevice() = runBlocking {
        val a = Phone()
        val b = Phone()
        val c = Phone()
        a.add("From A")
        assertNull(a.connect())
        val file = FakeDrive.syncFiles.single()
        c.add("From C")
        assertNull(c.connect())
        file.body = file.body.copyOf(file.body.size / 2)

        // The other files still come in, and B's own still goes up.
        b.add("From B")
        val problem = b.connect()
        assertTrue(problem!!, file.name in problem)
        assertEquals(problem, b.repo.settingsStore.current().driveSyncProblem)
        assertEquals(0L, b.lastSynced())
        assertTrue("From C" in b.titles())
        assertEquals(3, FakeDrive.syncFiles.size)
        assertNotNull(b.sync())

        assertNull(a.sync())
        assertNull(b.sync())
        assertNull(b.repo.settingsStore.current().driveSyncProblem)
        assertTrue(b.lastSynced() > 0)
        assertEquals(listOf("From A", "From B", "From C"), b.titles())
    }

    @Test
    fun aDamagedFileIsSentAgainAlsoWhenNothingChanged() = runBlocking {
        val a = Phone()
        a.add("Milk")
        assertNull(a.connect())
        val file = FakeDrive.syncFiles.single()
        val good = file.body.decodeToString()
        file.body = ByteArray(0)
        assertNull(a.sync())
        assertEquals(good, file.body.decodeToString())
    }

    @Test
    fun aFileFromANewerPurrdoAsksForTheUpdate() = runBlocking {
        val a = Phone()
        val b = Phone()
        a.add("Milk")
        assertNull(a.connect())
        FakeDrive.syncFiles.single().let { it.body = it.body.decodeToString().replace("\"format\":1", "\"format\":2").toByteArray() }
        assertTrue("Update Purrdo" in b.connect()!!)
        assertEquals(0L, b.lastSynced())
    }

    private companion object {
        const val TOKEN = "token"
    }
}
