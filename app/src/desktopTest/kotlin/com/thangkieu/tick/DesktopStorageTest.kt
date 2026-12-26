package com.thangkieu.tick

import com.thangkieu.tick.data.AppColor
import com.thangkieu.tick.data.BackupFiles
import com.thangkieu.tick.data.GoogleSignIn
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.TickRepository
import com.thangkieu.tick.data.inTransaction
import com.thangkieu.tick.data.tickDatabase
import com.thangkieu.tick.platform.DesktopApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** What only the Mac app does: its own database, settings file, backup folder and Google sign-in. */
class DesktopStorageTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun tasksListsAndSettingsAreKept() = runBlocking {
        // The repository is one for the whole app, so this is the only test that uses it.
        val repo = TickRepository.get(DesktopApp(temp.newFolder()))
        assertEquals(listOf("Personal", "Work", "Groceries"), repo.allLists().map { it.name })

        val id = repo.add(TaskEntity(title = "Water the plants"))
        repo.addSubtasks(id, listOf("Balcony", "Kitchen"))
        repo.setColor(AppColor.Plum)
        assertEquals("Water the plants", repo.task(id)?.title)
        assertEquals(AppColor.Plum, repo.settingsStore.current().color)

        // Another device's changes come in, and deleting and undoing work.
        val theirs = repo.syncState().let { s -> s.copy(tasks = s.tasks.mapValues { (_, t) -> t.copy(row = t.row.copy(title = "Water them all", updatedAt = t.row.updatedAt + 1)) }) }
        repo.mergeIn(listOf(theirs))
        val changed = repo.task(id)!!
        assertEquals("Water them all", changed.title)
        val steps = repo.delete(id)
        assertEquals(2, steps.size)
        repo.restore(changed, steps)
        assertEquals(2, repo.subtasks.first().size)
    }

    @Test
    fun aChangeThatFailsHalfwayLeavesNothing() = runBlocking {
        val db = tickDatabase(DesktopApp(temp.newFolder()))
        runCatching {
            db.inTransaction {
                db.dao().insert(TaskEntity(title = "Half"))
                error("stop")
            }
        }
        assertTrue(db.dao().allTasks().isEmpty())
        db.close()
    }

    @Test
    fun theWeeklyFolderKeepsTheLastFive() {
        val folder = temp.newFolder()
        File(folder, "mine.json").writeText("{}")
        for (day in 1..7) assertTrue(BackupFiles.writeToFolder(DesktopApp(temp.newFolder()), folder.path, "purrdo-backup-2026-12-0$day-0900.zip") { it.write(1) })
        assertEquals((3..7).map { "purrdo-backup-2026-12-0$it-0900.zip" } + "mine.json", folder.list()!!.sortedBy { if (it == "mine.json") "z" else it })
    }

    @Test
    fun onlyTheAnswerToThisSignInCounts() {
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { door ->
            fun visit(path: String) = Socket(door.inetAddress, door.localPort).use {
                it.getOutputStream().write("GET $path HTTP/1.1\r\n\r\n".toByteArray())
                it.getInputStream().readBytes().decodeToString().lineSequence().first()
            }
            val seen = mutableListOf<String>()
            val browser = thread { listOf("/favicon.ico", "/?code=bad&state=other", "/?state=mine&code=4%2Fgood").forEach { seen += visit(it) } }
            assertEquals("4/good", GoogleSignIn.waitForAnswer(door, "mine")["code"])
            browser.join()
            assertEquals(listOf("404", "404", "200"), seen.map { it.split(' ')[1] })
        }
    }

    /** The example from the PKCE standard, RFC 7636. */
    @Test
    fun theProofMatchesTheStandard() =
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", GoogleSignIn.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
}
