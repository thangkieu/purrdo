package com.thangkieu.tick.data

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One Purrdo backup file in Drive. The counts come from labels Purrdo puts on the file when it saves it. */
data class DriveFile(val id: String, val name: String, val createdAt: Long, val tasks: Int?, val lists: Int?)

/** One phone's sync file. [md5] changes whenever that phone sends something new. */
data class SyncFile(val id: String, val device: String, val md5: String?)

/** What came back when Purrdo asked Google for Drive access. */
sealed interface DriveAuth {
    data class Token(val token: String) : DriveAuth
    /** Google needs to show its permission screen first. */
    data class NeedsYou(val intent: PendingIntent) : DriveAuth
    data class Failed(val message: String) : DriveAuth
}

class DriveError(val code: Int, message: String) : Exception(message)

/**
 * Backups and sync files in your Google Drive. Purrdo asks only for drive.file, so it can see the files and the folder it makes
 * and nothing else in your Drive. Everything goes straight from the phone to Google; there's no Purrdo server.
 */
object DriveBackup {
    const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val FOLDER = "Purrdo backups"
    const val KEEP = 5
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
    // For backups: Google takes at most 5 MB the other way, and photos and videos go past that.
    private const val LARGE = "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id"
    private const val UPDATE = "https://www.googleapis.com/upload/drive/v3/files/%s?uploadType=media&fields=id"
    private const val FOLDER_TYPE = "application/vnd.google-apps.folder"

    /**
     * Asks Google for a Drive token. Once you've said yes, this comes back without showing anything. It asks for the
     * account you connected, so your tasks never go to another account on the phone. [pick] lets you choose the account.
     */
    suspend fun authorize(context: Context, pick: Boolean = false): DriveAuth = try {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE)))
        val email = SettingsStore(context).current().driveEmail
        if (pick) request.setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
        else if (email != null) request.setAccount(Account(email, "com.google"))
        val r: AuthorizationResult = Identity.getAuthorizationClient(context).authorize(request.build()).await()
        val pending = r.pendingIntent
        val token = r.accessToken
        when {
            r.hasResolution() && pending != null -> DriveAuth.NeedsYou(pending)
            token != null -> DriveAuth.Token(token)
            else -> DriveAuth.Failed("Google didn't give Purrdo access to Drive. Try again.")
        }
    } catch (e: ApiException) {
        DriveAuth.Failed(explain(e))
    } catch (e: Exception) {
        DriveAuth.Failed("Purrdo couldn't reach Google. Check your connection and try again.")
    }

    /** Reads the answer from Google's permission screen. */
    fun afterConsent(context: Context, data: Intent?): DriveAuth {
        if (data == null) return DriveAuth.Failed("Google Drive isn't connected.")
        return try {
            val token = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken
            if (token != null) DriveAuth.Token(token) else DriveAuth.Failed("Google didn't give Purrdo access to Drive. Try again.")
        } catch (e: ApiException) {
            DriveAuth.Failed(explain(e))
        }
    }

    private fun explain(e: ApiException): String = when (e.statusCode) {
        CommonStatusCodes.DEVELOPER_ERROR -> "Google Drive isn't set up for Purrdo yet (Google's code 10)."
        CommonStatusCodes.CANCELED, 12501 -> "Google Drive isn't connected."
        CommonStatusCodes.NETWORK_ERROR -> "Purrdo couldn't reach Google. Check your connection and try again."
        else -> "Purrdo couldn't connect to Google Drive (Google's code ${e.statusCode})."
    }

    /** Drops a token Google no longer accepts, so the next [authorize] gets a new one. */
    suspend fun forget(context: Context, token: String) {
        runCatching { Identity.getAuthorizationClient(context).clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
    }

    /** What to tell you when talking to Drive went wrong. */
    fun problem(e: Throwable): String = when {
        e is DriveError && (e.code == 401 || e.code == 403) ->
            "Google Drive turned Purrdo away (code ${e.code}). Try Disconnect, then Connect again."
        e is DriveError -> "Google Drive had a problem (code ${e.code}). Try again in a bit."
        else -> "Purrdo couldn't reach Google Drive. Check your connection and try again."
    }

    /** The email of the Google account, to show in Settings. Null if Google doesn't say. */
    suspend fun email(token: String): String? = withContext(Dispatchers.IO) {
        runCatching { JSONObject(call("GET", "$API/about?fields=user(emailAddress)", token)).getJSONObject("user").optString("emailAddress").ifBlank { null } }.getOrNull()
    }

    /** Finds the "Purrdo backups" folder Purrdo made before, or makes it. */
    suspend fun folder(token: String): String = withContext(Dispatchers.IO) {
        val q = "name = '$FOLDER' and mimeType = '$FOLDER_TYPE' and trashed = false"
        val found = JSONObject(call("GET", "$API/files?q=${enc(q)}&fields=files(id)&orderBy=createdTime&spaces=drive", token)).getJSONArray("files")
        if (found.length() > 0) return@withContext found.getJSONObject(0).getString("id")
        val body = JSONObject().put("name", FOLDER).put("mimeType", FOLDER_TYPE).toString().toByteArray()
        JSONObject(call("POST", "$API/files?fields=id", token, body, "application/json; charset=UTF-8")).getString("id")
    }

    /** Saves one backup, already written to [file], into the folder, then removes the oldest so only the last five stay. Returns how many are there. */
    suspend fun upload(token: String, data: BackupData, file: File): Int = withContext(Dispatchers.IO) {
        val folder = folder(token)
        val meta = JSONObject()
            .put("name", BackupFormat.fileName(data.savedAt))
            .put("mimeType", BackupPack.TYPE)
            .put("parents", org.json.JSONArray().put(folder))
            .put("appProperties", JSONObject().put("app", "purrdo").put("tasks", data.tasks.size.toString()).put("lists", data.lists.size.toString()))
        // The first call says what is coming and gets an address for it; the second sends the file there.
        val start = meta.toString().toByteArray()
        val address = exchange(
            "POST", LARGE, token, "application/json; charset=UTF-8", start.size.toLong(), { it.write(start) },
            mapOf("X-Upload-Content-Type" to BackupPack.TYPE, "X-Upload-Content-Length" to file.length().toString()),
        ) { it.getHeaderField("Location") ?: throw DriveError(it.responseCode, "Drive gave no address for the file") }
        exchange("PUT", address, token, BackupPack.TYPE, file.length(), { out -> file.inputStream().use { it.copyTo(out) } }, wait = 120_000) { }
        val all = list(token, folder)
        all.drop(KEEP).forEach { runCatching { call("DELETE", "$API/files/${it.id}", token) } }
        minOf(all.size, KEEP)
    }

    private fun create(token: String, meta: JSONObject, content: String) {
        val boundary = "purrdo" + System.currentTimeMillis()
        val body = buildString {
            append("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n")
            append(meta.toString())
            append("\r\n--$boundary\r\nContent-Type: application/json\r\n\r\n")
            append(content)
            append("\r\n--$boundary--\r\n")
        }.toByteArray()
        call("POST", UPLOAD, token, body, "multipart/related; boundary=$boundary")
    }

    /** Every phone's sync file, wherever in Drive it is now. */
    fun syncFiles(token: String): List<SyncFile> {
        val q = "appProperties has { key='kind' and value='sync' } and trashed = false"
        val found = mutableListOf<SyncFile>()
        var page = ""
        do {
            val o = JSONObject(call("GET", "$API/files?q=${enc(q)}&orderBy=createdTime&pageSize=100&spaces=drive&fields=nextPageToken,files(id,md5Checksum,appProperties)$page", token))
            o.getJSONArray("files").objects().mapTo(found) {
                SyncFile(it.getString("id"), it.getJSONObject("appProperties").optString("device"), it.optString("md5Checksum").ifBlank { null })
            }
            val next = o.optString("nextPageToken")
            page = "&pageToken=" + enc(next)
        } while (next.isNotBlank())
        return found
    }

    /** Writes this phone's sync file: over [id], or a new one when it has none yet. */
    suspend fun saveSyncFile(token: String, id: String?, device: String, json: String) {
        if (id != null) {
            // Not every HTTP stack lets PATCH through, so say it in a header, as Google allows.
            call("POST", UPDATE.format(id), token, json.toByteArray(), "application/json", override = "PATCH")
            return
        }
        val meta = JSONObject()
            .put("name", "purrdo-sync-${device.take(8)}.json")
            .put("mimeType", "application/json")
            .put("parents", org.json.JSONArray().put(folder(token)))
            .put("appProperties", JSONObject().put("app", "purrdo").put("kind", "sync").put("device", device))
        create(token, meta, json)
    }

    fun text(token: String, id: String): String = call("GET", "$API/files/$id?alt=media", token)

    /** The backups in the folder, newest first. */
    suspend fun list(token: String, folderId: String? = null): List<DriveFile> = withContext(Dispatchers.IO) {
        val folder = folderId ?: folder(token)
        val q = "'$folder' in parents and trashed = false and mimeType != '$FOLDER_TYPE'"
        val files = JSONObject(
            call("GET", "$API/files?q=${enc(q)}&orderBy=createdTime%20desc&pageSize=50&spaces=drive&fields=files(id,name,createdTime,appProperties)", token),
        ).getJSONArray("files")
        (0 until files.length()).map { i ->
            val o = files.getJSONObject(i)
            val props = o.optJSONObject("appProperties")
            DriveFile(
                id = o.getString("id"),
                name = o.optString("name"),
                createdAt = runCatching { Instant.parse(o.getString("createdTime")).toEpochMilli() }.getOrDefault(0L),
                tasks = props?.optString("tasks")?.toIntOrNull(),
                lists = props?.optString("lists")?.toIntOrNull(),
            )
        }.filter { BackupFormat.isBackup(it.name) }
    }

    /** Downloads one backup into [to]. */
    suspend fun download(token: String, id: String, to: File) = withContext(Dispatchers.IO) {
        exchange("GET", "$API/files/$id?alt=media", token) { c -> c.inputStream.use { from -> to.outputStream().use { from.copyTo(it) } } }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun call(method: String, url: String, token: String?, body: ByteArray? = null, type: String? = null, override: String? = null): String =
        exchange(
            method, url, token, type, body?.size?.toLong() ?: 0, body?.let { b -> { it.write(b) } },
            if (override != null) mapOf("X-HTTP-Method-Override" to override) else emptyMap(),
        ) { c -> c.inputStream.use { it.readBytes().decodeToString() } }

    /** One request. [send] writes its [length] bytes; [read] gets the answer once Drive has said yes. */
    private fun <T> exchange(
        method: String,
        url: String,
        token: String?,
        type: String? = null,
        length: Long = 0,
        send: ((OutputStream) -> Unit)? = null,
        headers: Map<String, String> = emptyMap(),
        wait: Int = 30_000,
        read: (HttpURLConnection) -> T,
    ): T {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = wait
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            if (send != null) {
                c.doOutput = true
                if (type != null) c.setRequestProperty("Content-Type", type)
                c.setFixedLengthStreamingMode(length)
                c.outputStream.use(send)
            }
            val code = c.responseCode
            if (code !in 200..299) throw DriveError(code, "Drive answered $code")
            return read(c)
        } finally {
            c.disconnect()
        }
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }
}
