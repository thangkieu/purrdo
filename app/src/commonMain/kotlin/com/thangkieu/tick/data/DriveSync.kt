package com.thangkieu.tick.data

import com.thangkieu.tick.platform.AppContext
import com.thangkieu.tick.platform.Device
import com.thangkieu.tick.platform.localFolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Keeps your phones the same through your own Drive. Each phone writes only its own file and reads the others',
 * so two phones never write over each other. The phone's own database stays the real one, so Purrdo works offline.
 */
object DriveSync {
    private val oneAtATime = Mutex()

    /** This device's own name in Drive, on its sync file and its backups. */
    suspend fun device(context: AppContext): String = withContext(Dispatchers.IO) { oneAtATime.withLock { Memory.load(context).device } }

    /**
     * Turns sync on, and has the next one read every file again. While sync was off you may have restored an old
     * backup, so what this device read before may no longer be in it.
     */
    suspend fun turnOn(context: AppContext) = withContext(Dispatchers.IO) {
        oneAtATime.withLock {
            Memory.load(context).let { Memory(it.device, emptyMap(), it.sent).save(context) }
            TickRepository.get(context).settingsStore.setDriveSync(true)
        }
    }

    /** Syncs once if sync is on. Null when it went through (or is off), otherwise what to tell you. */
    suspend fun run(context: AppContext, token: String? = null): String? = withContext(Dispatchers.IO) {
        oneAtATime.withLock {
            val repo = TickRepository.get(context)
            if (!repo.settingsStore.current().syncOn) return@withLock null
            val problem = try {
                when (val a = token?.let { DriveAuth.Token(it) } ?: DriveAccess.authorize(context)) {
                    is DriveAuth.Token -> withFreshToken(context, a.token) { sync(context, repo, it) }
                    is DriveAuth.NeedsYou -> "Google wants you to say yes again. Tap Sync now."
                    is DriveAuth.Failed -> a.message
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DriveBackup.problem(e)
            }
            repo.settingsStore.setSynced(if (problem == null) System.currentTimeMillis() else null, problem)
            problem
        }
    }

    /** Google can hand out a token that has just run out. Throw that one away and try once more. */
    private suspend fun withFreshToken(context: AppContext, token: String, work: suspend (String) -> String?): String? =
        try {
            work(token)
        } catch (e: DriveError) {
            if (e.code != 401) throw e
            DriveAccess.forget(context, token)
            val again = DriveAccess.authorize(context) as? DriveAuth.Token ?: throw e
            work(again.token)
        }

    /** Null when every file was read. A file that can't be read doesn't hold up the others. */
    private suspend fun sync(context: AppContext, repo: TickRepository, token: String): String? {
        val memory = Memory.load(context)
        val files = DriveBackup.syncFiles(token)
        val seen = mutableMapOf<String, String>()
        var problem: String? = null
        val news = files.filter { it.device != memory.device }.mapNotNull { f ->
            if (f.md5 != null && memory.seen[f.id] == f.md5) {
                seen[f.id] = f.md5
                return@mapNotNull null
            }
            // One that can't be read isn't remembered, so every sync tries it again.
            val text = DriveBackup.text(token, f.id)
            val state = SyncFormat.fromJson(text)
            if (state == null) problem = if (SyncFormat.isNewer(text)) NEWER else damaged(f.name)
            else if (f.md5 != null) seen[f.id] = f.md5
            state
        }
        if (news.isNotEmpty()) repo.mergeIn(news)

        val json = SyncFormat.toJson(repo.syncState())
        val sent = hash("SHA-256", json)
        val mine = files.firstOrNull { it.device == memory.device }
        // Also when the file in Drive isn't what this device sent, so a damaged one is put right.
        val differs = if (mine?.md5 != null) mine.md5 != hash("MD5", json) else sent != memory.sent
        if (mine == null || differs) DriveBackup.saveSyncFile(token, mine?.id, memory.device, json)
        Memory(memory.device, seen, sent).save(context)
        return problem
    }

    private val NEWER = "One of your devices has a newer Purrdo. Update Purrdo on this ${Device.name} to get its changes."

    private fun damaged(name: String) = "Purrdo couldn't read $name in your Drive. Open Purrdo on your other devices to send it again. " +
        "If it's from a device you no longer use, delete that file."

    private fun hash(kind: String, s: String) = MessageDigest.getInstance(kind).digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /**
     * What this phone remembers between syncs: its own name, which files it has read, and what it last sent.
     * Kept out of Android's backup, so a new phone set up from an old one gets a name and a file of its own.
     */
    private class Memory(val device: String, val seen: Map<String, String>, val sent: String?) {
        fun save(context: AppContext) = file(context).writeText(
            JSONObject().put("device", device).put("seen", JSONObject(seen)).put("sent", sent ?: JSONObject.NULL).put("reads", READS).toString(),
        )

        companion object {
            /**
             * Goes up when the files have to be read once more after an update: because Purrdo learned to read something
             * new in them (2: subtasks), or a restore may have left out what they hold (3).
             */
            private const val READS = 3

            private fun file(context: AppContext) = File(context.localFolder, "drive-sync.json")

            fun load(context: AppContext): Memory = runCatching {
                val o = JSONObject(file(context).readText())
                val seen = if (o.optInt("reads", 1) == READS) o.getJSONObject("seen") else JSONObject()
                Memory(o.getString("device"), seen.keys().asSequence().associateWith { seen.getString(it) }, if (o.isNull("sent")) null else o.getString("sent"))
            }.getOrElse { Memory(SyncIds.new(), emptyMap(), null).also { it.save(context) } }
        }
    }
}
