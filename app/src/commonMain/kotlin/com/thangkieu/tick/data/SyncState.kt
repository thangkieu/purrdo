package com.thangkieu.tick.data

import org.json.JSONArray
import org.json.JSONObject

/** A task as every phone sees it. [row] has no id or list id, because those differ from phone to phone. */
data class SyncTask(val row: TaskEntity, val list: String?)

/** A subtask as every phone sees it. [row] has no id or task id; [task] is the shared id of its task. */
data class SyncSubtask(val row: SubtaskEntity, val task: String)

/**
 * Everything one phone knows: its lists, tasks and subtasks by their shared id, and when each deleted one was deleted.
 * Merging is the same in any order and any number of times, so phones that have seen each other's files always agree.
 */
data class SyncState(
    val lists: Map<String, ListEntity> = emptyMap(),
    val tasks: Map<String, SyncTask> = emptyMap(),
    val gone: Map<String, Long> = emptyMap(),
    val subtasks: Map<String, SyncSubtask> = emptyMap(),
) {
    /** The later change to a task, subtask or list wins. A delete wins over any change made before it. */
    operator fun plus(other: SyncState): SyncState {
        val gone = join(gone, other.gone) { a, b -> maxOf(a, b) }
        fun alive(uid: String, updatedAt: Long) = gone[uid].let { it == null || updatedAt > it }
        return SyncState(
            lists = join(lists, other.lists) { a, b -> later(a, b, ListEntity::updatedAt) }.filter { alive(it.key, it.value.updatedAt) },
            tasks = join(tasks, other.tasks) { a, b -> later(a, b) { it.row.updatedAt } }.filter { alive(it.key, it.value.row.updatedAt) },
            gone = gone,
            subtasks = join(subtasks, other.subtasks) { a, b -> later(a, b) { it.row.updatedAt } }.filter { alive(it.key, it.value.row.updatedAt) },
        )
    }

    /**
     * Leaves out subtasks whose task is gone. Do this once everything is merged, not in between: a file still to come
     * may bring the task back.
     */
    fun withoutStrays(): SyncState = copy(subtasks = subtasks.filterValues { it.task in tasks })

    private fun <T> join(a: Map<String, T>, b: Map<String, T>, pick: (T, T) -> T): Map<String, T> =
        a + b.mapValues { (k, v) -> a[k]?.let { pick(it, v) } ?: v }

    /** When both changed in the same millisecond any choice will do, as long as every phone makes the same one. */
    private fun <T> later(a: T, b: T, at: (T) -> Long): T = when {
        at(a) != at(b) -> if (at(a) > at(b)) a else b
        else -> if (a.toString() >= b.toString()) a else b
    }
}

/** The shared ids that tie the same task, subtask or list together on different phones. */
object SyncIds {
    fun new(): String = java.util.UUID.randomUUID().toString()

    /**
     * For a task from before sync. Phones that got it from the same backup work out the same id, so it isn't doubled.
     * Must match the SQL in TickDatabases.MIGRATION_4_5.
     */
    fun oldTask(createdAt: Long, id: Long) = "task-$createdAt-$id"

    /** For a list from before sync, by name, so every phone's "Groceries" is one list. [taken] are the ids in use. */
    fun oldList(name: String, id: Long, taken: Set<String>): String {
        val byName = "list-" + name.trim().map { if (it in 'A'..'Z') it.lowercaseChar() else it }.joinToString("")
        return if (byName in taken) "$byName-$id" else byName
    }
}

/** The file each phone keeps in Drive for the others to read. */
object SyncFormat {
    private const val KIND = "sync"
    private const val FORMAT = 1

    /** The same state always gives the same text, so a phone can tell when it has nothing new to send. */
    fun toJson(s: SyncState): String = JSONObject()
        .put("app", BackupFormat.APP)
        .put("kind", KIND)
        .put("format", FORMAT)
        .put("lists", JSONArray().apply { s.lists.toSortedMap().values.forEach { put(BackupFormat.listJson(it).also { o -> o.remove("id") }) } })
        .put("tasks", JSONArray().apply {
            s.tasks.toSortedMap().values.forEach { t ->
                put(BackupFormat.taskJson(t.row).also { o -> o.remove("id"); o.remove("listId") }.put("list", t.list ?: JSONObject.NULL))
            }
        })
        .put("subtasks", JSONArray().apply {
            s.subtasks.toSortedMap().values.forEach { t ->
                put(BackupFormat.subtaskJson(t.row).also { o -> o.remove("id"); o.remove("taskId") }.put("task", t.task))
            }
        })
        .put("gone", JSONArray().apply { s.gone.toSortedMap().forEach { (uid, at) -> put(JSONObject().put("uid", uid).put("at", at)) } })
        .toString()

    /** Whether a file [fromJson] can't read comes from a newer Purrdo, rather than being damaged. */
    fun isNewer(text: String): Boolean = runCatching {
        JSONObject(text).let { it.optString("app") == BackupFormat.APP && it.optString("kind") == KIND && it.getInt("format") > FORMAT }
    }.getOrDefault(false)

    /** Null when this isn't a sync file this version of Purrdo can read. */
    fun fromJson(text: String): SyncState? = runCatching {
        val root = JSONObject(text)
        if (root.optString("app") != BackupFormat.APP || root.optString("kind") != KIND || root.getInt("format") > FORMAT) return null
        SyncState(
            lists = root.getJSONArray("lists").objects().map { BackupFormat.listFrom(it) }.associateBy { it.uid },
            tasks = root.getJSONArray("tasks").objects()
                .map { o -> SyncTask(BackupFormat.taskFrom(o), if (o.isNull("list")) null else o.getString("list")) }
                .associateBy { it.row.uid },
            gone = root.getJSONArray("gone").objects().associate { it.getString("uid") to it.getLong("at") },
            // A phone with an older Purrdo sends no subtasks.
            subtasks = root.optJSONArray("subtasks")?.objects().orEmpty()
                .map { o -> SyncSubtask(BackupFormat.subtaskFrom(o), o.getString("task")) }
                .associateBy { it.row.uid },
        ).takeIf { s -> (s.lists.keys + s.tasks.keys + s.gone.keys + s.subtasks.keys).none { it.isBlank() } }
    }.getOrNull()
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
