package com.thangkieu.tick.data

import com.thangkieu.tick.platform.AppContext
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

    /** Syncs once if sync is on. Null when it went through (or is off), otherwise what to tell you. */
    suspend fun run(context: AppContext, token: String? = null): String? = withContext(Dispatchers.IO) {
        oneAtATime.withLock {
            val repo = TickRepository.get(context)
            if (!repo.settingsStore.current().syncOn) return@withLock null
            val problem = try {
                when (val a = token?.let { DriveAuth.Token(it) } ?: DriveAccess.authorize(context)) {
                    is DriveAuth.Token -> {
                        withFreshToken(context, a.token) { sync(context, repo, it) }
                        null
                    }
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
    private suspend fun withFreshToken(context: AppContext, token: String, work: suspend (String) -> Unit) {
        try {
            work(token)
        } catch (e: DriveError) {
            if (e.code != 401) throw e
            DriveAccess.forget(context, token)
            val again = DriveAccess.authorize(context) as? DriveAuth.Token ?: throw e
            work(again.token)
        }
    }

    private suspend fun sync(context: AppContext, repo: TickRepository, token: String) {
        val memory = Memory.load(context)
        val files = DriveBackup.syncFiles(token)
        val seen = mutableMapOf<String, String>()
        val news = files.filter { it.device != memory.device }.mapNotNull { f ->
            if (f.md5 != null && memory.seen[f.id] == f.md5) {
                seen[f.id] = f.md5
                return@mapNotNull null
            }
            SyncFormat.fromJson(DriveBackup.text(token, f.id))?.also { if (f.md5 != null) seen[f.id] = f.md5 }
        }
        if (news.isNotEmpty()) repo.mergeIn(news)

        val json = SyncFormat.toJson(repo.syncState())
        val hash = sha256(json)
        val mine = files.firstOrNull { it.device == memory.device }
        if (mine == null || hash != memory.sent) DriveBackup.saveSyncFile(token, mine?.id, memory.device, json)
        Memory(memory.device, seen, hash).save(context)
    }

    private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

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
             * Goes up when Purrdo learns to read something new in the files (2: subtasks). After such an update it reads
             * the files it has already seen once more, because it left the new part out the last time.
             */
            private const val READS = 2

            private fun file(context: AppContext) = File(context.localFolder, "drive-sync.json")

            fun load(context: AppContext): Memory = runCatching {
                val o = JSONObject(file(context).readText())
                val seen = if (o.optInt("reads", 1) == READS) o.getJSONObject("seen") else JSONObject()
                Memory(o.getString("device"), seen.keys().asSequence().associateWith { seen.getString(it) }, if (o.isNull("sent")) null else o.getString("sent"))
            }.getOrElse { Memory(SyncIds.new(), emptyMap(), null).also { it.save(context) } }
        }
    }
}
