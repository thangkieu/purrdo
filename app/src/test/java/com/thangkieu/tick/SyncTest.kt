package com.thangkieu.tick

import com.thangkieu.tick.data.BackupData
import com.thangkieu.tick.data.BackupFormat
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.SubtaskEntity
import com.thangkieu.tick.data.SyncFormat
import com.thangkieu.tick.data.SyncIds
import com.thangkieu.tick.data.SyncState
import com.thangkieu.tick.data.SyncSubtask
import com.thangkieu.tick.data.SyncTask
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.withEdits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncTest {
    private fun task(uid: String, title: String, at: Long, list: String? = null) =
        uid to SyncTask(TaskEntity(title = title, createdAt = 1, uid = uid, updatedAt = at), list)

    private fun list(uid: String, name: String, at: Long) = uid to ListEntity(name = name, color = 1, uid = uid, updatedAt = at)

    private fun titles(s: SyncState) = s.tasks.values.map { it.row.title }.sorted()

    @Test
    fun tasksFromBothPhonesAreKept() {
        val a = SyncState(tasks = mapOf(task("1", "Milk", 1)))
        val b = SyncState(tasks = mapOf(task("2", "Eggs", 1)))
        assertEquals(listOf("Eggs", "Milk"), titles(a + b))
    }

    @Test
    fun theLaterChangeWins() {
        val a = SyncState(tasks = mapOf(task("1", "Milk", 5)))
        val b = SyncState(tasks = mapOf(task("1", "Oat milk", 9)))
        assertEquals(listOf("Oat milk"), titles(a + b))
        assertEquals(a + b, b + a)
    }

    @Test
    fun aDeletedTaskStaysDeleted() {
        val deleted = SyncState(gone = mapOf("1" to 6L))
        val old = SyncState(tasks = mapOf(task("1", "Milk", 5)))
        assertEquals(emptyList<String>(), titles(deleted + old))
        assertEquals(emptyList<String>(), titles(old + deleted + old))
    }

    @Test
    fun aTaskChangedOrPutBackAfterTheDeleteStays() {
        val deleted = SyncState(gone = mapOf("1" to 6L))
        val later = SyncState(tasks = mapOf(task("1", "Milk", 7)))
        assertEquals(listOf("Milk"), titles(deleted + later))
        assertEquals(listOf("Milk"), titles(later + deleted))
    }

    @Test
    fun everyOrderGivesTheSameAnswer() {
        val phones = listOf(
            SyncState(mapOf(list("l", "Work", 1)), mapOf(task("1", "A", 5, "l"), task("2", "B", 3)), mapOf("3" to 4L)),
            SyncState(mapOf(list("l", "Office", 2)), mapOf(task("1", "A2", 5), task("3", "C", 4)), mapOf("2" to 2L)),
            SyncState(emptyMap(), mapOf(task("3", "C2", 5), task("2", "B2", 3)), mapOf("l" to 2L)),
        )
        val answers = listOf(listOf(0, 1, 2), listOf(0, 2, 1), listOf(1, 0, 2), listOf(1, 2, 0), listOf(2, 0, 1), listOf(2, 1, 0))
            .flatMap { o -> val (a, b, c) = o.map { phones[it] }; listOf((a + b) + c, a + (b + c), a + b + c + a + b) }
        assertEquals(1, answers.toSet().size)
    }

    @Test
    fun theFileCarriesEverything() {
        val full = TaskEntity(
            title = "Vet \u2764 \"now\"", notes = "a\nb", dueDate = 20000, dueMinute = 90, remind = true, remindOffset = 10,
            done = true, doneAt = 8, createdAt = 3, priority = 2, uid = "t", updatedAt = 9,
        )
        val s = SyncState(
            mapOf("l" to ListEntity(name = "Pets", color = -5, position = 2, icon = "pets", uid = "l", updatedAt = 4)),
            mapOf("t" to SyncTask(full, "l")),
            mapOf("x" to 7L),
            mapOf("s" to SyncSubtask(SubtaskEntity(taskId = 0, title = "Bring the card", done = true, position = 3, uid = "s", updatedAt = 5), "t")),
        )
        assertEquals(s, SyncFormat.fromJson(SyncFormat.toJson(s)))
    }

    @Test
    fun otherFilesAreLeftAlone() {
        assertNull(SyncFormat.fromJson("not json"))
        assertNull(SyncFormat.fromJson(BackupFormat.toJson(BackupData(1, emptyList(), emptyList(), null))))
        assertNull(SyncFormat.fromJson(SyncFormat.toJson(SyncState()).replace("\"format\":1", "\"format\":99")))
        assertEquals(true, SyncFormat.isNewer(SyncFormat.toJson(SyncState()).replace("\"format\":1", "\"format\":99")))
        assertEquals(false, SyncFormat.isNewer("{\"app\":\"Purrdo\""))
    }

    @Test
    fun anOldBackupGetsTheSameIdsOnEveryPhone() {
        val old = """{"app":"Purrdo","format":1,"savedAt":1,"lists":[{"id":2,"name":"work","color":5},{"id":1,"name":"Work","color":5}],
            "tasks":[{"id":4,"title":"Milk","createdAt":50,"done":true,"doneAt":70,"listId":2}]}"""
        val b = BackupFormat.fromJson(old)!!
        assertEquals(listOf("list-work", "list-work-2"), b.lists.map { it.uid })
        assertEquals("task-50-4" to 70L, b.tasks.single().let { it.uid to it.updatedAt })
        assertEquals("list-work", SyncIds.oldList(" Work ", 9, emptySet()))
    }

    @Test
    fun backupsKeepTheSharedIds() {
        val t = TaskEntity(id = 4, title = "Milk", uid = "abc", updatedAt = 12)
        assertEquals(t, BackupFormat.fromJson(BackupFormat.toJson(BackupData(1, listOf(t), emptyList(), null)))!!.tasks.single())
    }

    private fun step(uid: String, title: String, at: Long, task: String = "1", done: Boolean = false) =
        uid to SyncSubtask(SubtaskEntity(taskId = 0, title = title, done = done, uid = uid, updatedAt = at), task)

    private fun steps(s: SyncState) = s.subtasks.values.map { it.row.title }.sorted()

    @Test
    fun subtasksFromBothPhonesAreJoinedAndTheTaskKeepsItsOwnChange() {
        val a = SyncState(tasks = mapOf(task("1", "Trip", 9)), subtasks = mapOf(step("a", "Pack", 1), step("b", "Book", 2)))
        val b = SyncState(tasks = mapOf(task("1", "Holiday", 3)), subtasks = mapOf(step("a", "Pack", 5, done = true), step("c", "Pay", 2)))
        val both = a + b
        assertEquals(both, b + a)
        assertEquals(listOf("Trip"), titles(both))
        assertEquals(listOf("Book", "Pack", "Pay"), steps(both))
        assertEquals(true, both.subtasks.getValue("a").row.done)
    }

    @Test
    fun aDeletedSubtaskStaysDeleted() {
        val t = mapOf(task("1", "Trip", 1))
        val old = SyncState(tasks = t, subtasks = mapOf(step("a", "Pack", 5)))
        assertEquals(emptyList<String>(), steps(SyncState(tasks = t, gone = mapOf("a" to 6L)) + old))
    }

    @Test
    fun aDeletedTaskTakesItsSubtasksButComesBackWithThem() {
        val here = SyncState(tasks = mapOf(task("1", "Trip", 5)), subtasks = mapOf(step("a", "Pack", 9)))
        val deleted = here + SyncState(gone = mapOf("1" to 6L))
        assertEquals(emptyList<String>(), steps(deleted.withoutStrays()))
        val later = SyncState(tasks = mapOf(task("1", "Long trip", 7)))
        assertEquals(listOf("Pack"), steps((deleted + later).withoutStrays()))
    }

    @Test
    fun aPhoneWithoutSubtasksDoesNotRemoveThem() {
        val old = """{"app":"Purrdo","kind":"sync","format":1,"lists":[],"tasks":[{"uid":"1","title":"Trip","createdAt":1,"updatedAt":9,"list":null}],"gone":[]}"""
        val mine = SyncState(tasks = mapOf(task("1", "Tri", 5)), subtasks = mapOf(step("a", "Pack", 1)))
        assertEquals(listOf("Pack"), steps(mine + SyncFormat.fromJson(old)!!))
    }

    @Test
    fun backupsCarrySubtasksAndOldOnesStillOpen() {
        val t = TaskEntity(id = 4, title = "Trip", uid = "t", updatedAt = 1)
        val s = SubtaskEntity(id = 8, taskId = 4, title = "Pack", done = true, position = 2, uid = "s", updatedAt = 3)
        val stray = s.copy(id = 9, taskId = 77, uid = "x")
        val json = BackupFormat.toJson(BackupData(1, listOf(t), emptyList(), null, listOf(s, stray)))
        assertEquals(listOf(s), BackupFormat.fromJson(json)!!.subtasks)
        val old = """{"app":"Purrdo","format":1,"savedAt":1,"lists":[],"tasks":[{"id":4,"title":"Milk","createdAt":50}]}"""
        assertEquals(emptyList<SubtaskEntity>(), BackupFormat.fromJson(old)!!.subtasks)
    }

    @Test
    fun anEditKeepsWhatAnotherPhoneChangedMeanwhile() {
        val was = TaskEntity(id = 1, title = "Vet", dueDate = 5, dueMinute = 60, remind = true, uid = "t", updatedAt = 1)
        val mine = was.copy(title = "Vet for Miso", dueMinute = null)
        val theirs = was.copy(notes = "Bring the card", dueDate = 6, dueMinute = 90, done = true, doneAt = 7, updatedAt = 8)
        assertEquals(theirs.copy(title = "Vet for Miso", dueMinute = null), theirs.withEdits(was, mine))
        assertEquals(theirs, theirs.withEdits(was, was))
    }
}
