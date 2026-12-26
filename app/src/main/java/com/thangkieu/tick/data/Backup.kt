package com.thangkieu.tick.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Your photos and videos in a backup: how each one sits, in your order, and the one [shown].
 * [stills] counts the [videos] that would come back as only a picture, because this copy was saved without them.
 */
data class Covers(val list: List<PhotoRef>, val shown: String?, val videos: Set<String> = emptySet(), val stills: Int = 0)

/** Everything a backup file holds. */
data class BackupData(
    val savedAt: Long,
    val tasks: List<TaskEntity>,
    val lists: List<ListEntity>,
    val settings: AppSettings?,
    val subtasks: List<SubtaskEntity> = emptyList(),
    /** Null in backups from before photos were in them; restoring one leaves your photos alone. */
    val covers: Covers? = null,
    /** The file the pictures are in, once it has been read. */
    val pack: File? = null,
)

object BackupFormat {
    const val APP = "Purrdo"
    private const val FORMAT = 1

    fun listJson(l: ListEntity): JSONObject = JSONObject()
        .put("id", l.id)
        .put("name", l.name)
        .put("color", l.color)
        .put("position", l.position)
        .put("icon", l.icon ?: JSONObject.NULL)
        .put("uid", l.uid)
        .put("updatedAt", l.updatedAt)

    fun taskJson(t: TaskEntity): JSONObject = JSONObject()
        .put("id", t.id)
        .put("title", t.title)
        .put("notes", t.notes)
        .put("dueDate", t.dueDate ?: JSONObject.NULL)
        .put("dueMinute", t.dueMinute ?: JSONObject.NULL)
        .put("remind", t.remind)
        .put("remindOffset", t.remindOffset)
        .put("listId", t.listId ?: JSONObject.NULL)
        .put("done", t.done)
        .put("doneAt", t.doneAt ?: JSONObject.NULL)
        .put("createdAt", t.createdAt)
        .put("repeat", t.repeatRule ?: JSONObject.NULL)
        .put("priority", t.priority)
        .put("uid", t.uid)
        .put("updatedAt", t.updatedAt)

    fun subtaskJson(s: SubtaskEntity): JSONObject = JSONObject()
        .put("id", s.id)
        .put("taskId", s.taskId)
        .put("title", s.title)
        .put("done", s.done)
        .put("position", s.position)
        .put("uid", s.uid)
        .put("updatedAt", s.updatedAt)

    fun subtaskFrom(o: JSONObject) = SubtaskEntity(
        id = o.optLong("id"),
        taskId = o.optLong("taskId"),
        title = o.getString("title"),
        done = o.optBoolean("done"),
        position = o.optInt("position"),
        uid = o.getString("uid"),
        updatedAt = o.optLong("updatedAt"),
    )

    /** Backups from before sync have no uid; the caller fills it in. */
    fun listFrom(o: JSONObject) = ListEntity(
        id = o.optLong("id"),
        name = o.getString("name"),
        color = o.getInt("color"),
        position = o.optInt("position"),
        icon = o.optStringOrNull("icon"),
        uid = o.optString("uid"),
        updatedAt = o.optLong("updatedAt"),
    )

    fun taskFrom(o: JSONObject) = TaskEntity(
        id = o.optLong("id"),
        title = o.getString("title"),
        notes = o.optString("notes"),
        dueDate = o.optLongOrNull("dueDate"),
        dueMinute = o.optLongOrNull("dueMinute")?.toInt(),
        remind = o.optBoolean("remind"),
        remindOffset = o.optInt("remindOffset"),
        listId = o.optLongOrNull("listId"),
        done = o.optBoolean("done"),
        doneAt = o.optLongOrNull("doneAt"),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        repeatRule = o.optStringOrNull("repeat")?.takeIf { Repeat.decode(it) != null },
        priority = o.optInt("priority", 0).coerceIn(0, 3),
        uid = o.optString("uid"),
        updatedAt = o.optLong("updatedAt"),
    )

    fun toJson(data: BackupData): String {
        val root = JSONObject()
        root.put("app", APP)
        root.put("format", FORMAT)
        root.put("savedAt", data.savedAt)
        root.put("lists", JSONArray().apply { data.lists.forEach { put(listJson(it)) } })
        root.put("tasks", JSONArray().apply { data.tasks.forEach { put(taskJson(it)) } })
        root.put("subtasks", JSONArray().apply { data.subtasks.forEach { put(subtaskJson(it)) } })
        data.settings?.let { s ->
            root.put(
                "settings",
                JSONObject()
                    .put("color", s.color.name)
                    .put("matchWallpaper", s.matchWallpaper)
                    .put("theme", s.themeMode.name)
                    .put("confirmDelete", s.confirmDelete)
                    .put("backdrop", s.backdrop.name)
                    .put("photoDim", s.dim.toDouble())
                    .put("blur", s.blur.toDouble())
                    .put("photoChange", s.photoChange.name)
                    .put("photoTap", s.photoTap.name)
                    .put("matchPhoto", s.matchPhoto)
                    .put("falling", s.falling.name)
                    .put("pileUp", s.pileUp)
                    .put("showCompleted", s.showCompleted)
                    .put("sort", s.sortMode.name)
                    .put("groupByDate", s.groupByDate),
            )
        }
        data.covers?.let { c ->
            val list = JSONArray()
            c.list.forEach { r ->
                list.put(
                    JSONObject().put("id", r.id).put("zoom", r.zoom.toDouble()).put("x", r.x.toDouble()).put("y", r.y.toDouble())
                        .put("video", r.id in c.videos),
                )
            }
            root.put("covers", JSONObject().put("shown", c.shown ?: JSONObject.NULL).put("list", list))
        }
        return root.toString(1)
    }

    /** Reads a backup file. Null when it isn't a Purrdo backup or can't be read. */
    fun fromJson(text: String): BackupData? = runCatching {
        val root = JSONObject(text)
        if (root.optString("app") != APP) return null
        val taken = mutableSetOf<String>()
        val lists = root.getJSONArray("lists").objects().map { listFrom(it) }.sortedBy { it.id }.map { l ->
            if (l.uid.isNotBlank()) l else l.copy(uid = SyncIds.oldList(l.name, l.id, taken).also { taken += it }, updatedAt = 1)
        }
        val listIds = lists.map { it.id }.toSet()
        val tasks = root.getJSONArray("tasks").objects().map { o ->
            val t = taskFrom(o).let { t -> t.copy(listId = t.listId?.takeIf { it in listIds }) }
            if (t.uid.isNotBlank()) t
            else t.copy(uid = SyncIds.oldTask(t.createdAt, t.id), updatedAt = maxOf(t.createdAt, t.doneAt ?: 0))
        }
        // Backups from before subtasks have none.
        val taskIds = tasks.map { it.id }.toSet()
        val subtasks = root.optJSONArray("subtasks")?.objects().orEmpty().map { subtaskFrom(it) }.filter { it.taskId in taskIds }
        val settings = root.optJSONObject("settings")?.let { o ->
            AppSettings(
                color = AppColor.from(o.optString("color")),
                matchWallpaper = o.optBoolean("matchWallpaper"),
                themeMode = ThemeMode.from(o.optString("theme")),
                confirmDelete = o.optBoolean("confirmDelete", true),
                backdrop = Backdrop.from(o.optString("backdrop")),
                dim = o.optDouble("photoDim", 0.0).toFloat(),
                blur = o.optDouble("blur", 0.0).toFloat(),
                photoChange = PhotoChange.from(o.optString("photoChange")),
                photoTap = PhotoTap.from(o.optString("photoTap")),
                matchPhoto = o.optBoolean("matchPhoto", true),
                falling = FallingEffect.from(o.optString("falling")),
                pileUp = o.optBoolean("pileUp", false),
                showCompleted = o.optBoolean("showCompleted"),
                sortMode = SortMode.from(o.optString("sort")),
                groupByDate = o.optBoolean("groupByDate", true),
            )
        }
        BackupData(root.optLong("savedAt"), tasks, lists, settings, subtasks, root.optJSONObject("covers")?.let { coversFrom(it) })
    }.getOrNull()

    // The ids become file names, so anything that isn't one of Purrdo's is left out.
    private val coverId = Regex("[A-Za-z0-9-]{1,40}")

    private fun coversFrom(o: JSONObject): Covers {
        val found = o.getJSONArray("list").objects().filter { coverId.matches(it.optString("id")) }.distinctBy { it.getString("id") }.take(Photos.MAX)
        fun JSONObject.part(key: String, or: Double, within: ClosedFloatingPointRange<Float>) =
            optDouble(key, or).takeIf { it.isFinite() }?.toFloat()?.coerceIn(within) ?: or.toFloat()
        return Covers(
            list = found.map { PhotoRef(it.getString("id"), it.part("zoom", 1.0, 1f..4f), it.part("x", 0.5, 0f..1f), it.part("y", 0.4, 0f..1f)) },
            shown = o.optStringOrNull("shown"),
            videos = found.filter { it.optBoolean("video") }.map { it.getString("id") }.toSet(),
        )
    }

    private fun JSONObject.optLongOrNull(key: String): Long? = if (isNull(key) || !has(key)) null else optLong(key)
    private fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key) || !has(key)) null else optString(key)

    /** "purrdo-backup-2026-12-16-0912.zip" */
    fun fileName(at: Long): String =
        "purrdo-backup-" + LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")) + ".zip"

    /** Whether a file is one of Purrdo's backups, from now or from before photos were in them. */
    fun isBackup(name: String) = name.startsWith("purrdo-backup-") && (name.endsWith(".zip") || name.endsWith(".json"))
}

/** Reading and writing backup files: one you pick, the weekly folder, and the safety copy made before a restore. */
object BackupFiles {
    private const val KEEP = 5

    /** Far more than a full backup needs. Stops a wrongly picked film from filling the phone. */
    private const val LARGEST = 600L * 1024 * 1024

    fun safetyFile(context: Context) = File(context.filesDir, "before-restore.json")

    /** Where a backup waits while you decide about restoring it. */
    fun pickedFile(context: Context) = File(context.cacheDir, "backup-to-restore")

    fun write(context: Context, uri: Uri, save: (OutputStream) -> Unit): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri, "wt")?.use(save) != null
    }.getOrDefault(false)

    /** Copies a file you picked to [pickedFile]. Null when it can't be read. */
    fun fetch(context: Context, uri: Uri): File? {
        val to = pickedFile(context)
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)!!.use { from ->
                to.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var total = 0L
                    while (true) {
                        val n = from.read(buf)
                        if (n < 0) break
                        total += n
                        check(total <= LARGEST) { "Too big for a backup" }
                        out.write(buf, 0, n)
                    }
                }
            }
        }.isSuccess
        if (!ok) to.delete()
        return to.takeIf { ok }
    }

    /** Saves a new file into the weekly folder and removes the oldest so only the last five stay. */
    fun writeToFolder(context: Context, folder: Uri, name: String, save: (OutputStream) -> Unit): Boolean = runCatching {
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val doc = DocumentsContract.createDocument(context.contentResolver, parent, BackupPack.TYPE, name) ?: return false
        if (!write(context, doc, save)) {
            // Half a backup would take the place of a good one.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, doc) }
            return false
        }
        prune(context, folder)
        true
    }.getOrDefault(false)

    private fun prune(context: Context, folder: Uri) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val found = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                if (BackupFormat.isBackup(name)) found += id to name
            }
        }
        // The names carry the date and time, so sorting by name puts the newest last.
        found.sortedBy { it.second }.dropLast(KEEP).forEach { (id, _) ->
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(folder, id)) }
        }
    }
}
