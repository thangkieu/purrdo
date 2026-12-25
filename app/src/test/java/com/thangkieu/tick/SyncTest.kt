package com.thangkieu.tick

import com.thangkieu.tick.data.BackupData
import com.thangkieu.tick.data.BackupFormat
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.SyncFormat
import com.thangkieu.tick.data.SyncIds
import com.thangkieu.tick.data.SyncState
import com.thangkieu.tick.data.SyncTask
import com.thangkieu.tick.data.TaskEntity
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
        )
        assertEquals(s, SyncFormat.fromJson(SyncFormat.toJson(s)))
    }

    @Test
    fun otherFilesAreLeftAlone() {
        assertNull(SyncFormat.fromJson("not json"))
        assertNull(SyncFormat.fromJson(BackupFormat.toJson(BackupData(1, emptyList(), emptyList(), null))))
        assertNull(SyncFormat.fromJson(SyncFormat.toJson(SyncState()).replace("\"format\":1", "\"format\":99")))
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
}
