package com.thangkieu.tick.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One Purrdo backup file in Drive. The counts come from labels Purrdo puts on the file when it saves it. */
data class DriveFile(val id: String, val name: String, val createdAt: Long, val tasks: Int?, val lists: Int?)

/** What came back when Purrdo asked Google for Drive access. */
sealed interface DriveAuth {
    data class Token(val token: String) : DriveAuth
    /** Google needs to show its permission screen first. */
    data class NeedsYou(val intent: PendingIntent) : DriveAuth
    data class Failed(val message: String) : DriveAuth
}

class DriveError(val code: Int, message: String) : Exception(message)

/**
 * Backups in your Google Drive. Purrdo asks only for drive.file, so it can see the files and the folder it makes
 * and nothing else in your Drive. Everything goes straight from the phone to Google; there's no Purrdo server.
 */
object DriveBackup {
    const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val FOLDER = "Purrdo backups"
    const val KEEP = 5
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
    private const val FOLDER_TYPE = "application/vnd.google-apps.folder"

    private fun request() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    /** Asks Google for a Drive token. Once you've said yes, this comes back without showing anything. */
    suspend fun authorize(context: Context): DriveAuth = try {
        val r: AuthorizationResult = Identity.getAuthorizationClient(context).authorize(request()).await()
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

    /** Saves one backup into the folder, then removes the oldest so only the last five stay. Returns how many are there. */
    suspend fun upload(token: String, data: BackupData): Int = withContext(Dispatchers.IO) {
        val folder = folder(token)
        val meta = JSONObject()
            .put("name", BackupFormat.fileName(data.savedAt))
            .put("mimeType", "application/json")
            .put("parents", org.json.JSONArray().put(folder))
            .put("appProperties", JSONObject().put("app", "purrdo").put("tasks", data.tasks.size.toString()).put("lists", data.lists.size.toString()))
        val boundary = "purrdo" + System.currentTimeMillis()
        val body = buildString {
            append("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n")
            append(meta.toString())
            append("\r\n--$boundary\r\nContent-Type: application/json\r\n\r\n")
            append(BackupFormat.toJson(data))
            append("\r\n--$boundary--\r\n")
        }.toByteArray()
        call("POST", UPLOAD, token, body, "multipart/related; boundary=$boundary")
        val all = list(token, folder)
        all.drop(KEEP).forEach { runCatching { call("DELETE", "$API/files/${it.id}", token) } }
        minOf(all.size, KEEP)
    }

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
        }.filter { it.name.startsWith("purrdo-backup-") && it.name.endsWith(".json") }
    }

    /** Downloads one backup. Null when it isn't a Purrdo backup. */
    suspend fun read(token: String, id: String): BackupData? = withContext(Dispatchers.IO) {
        BackupFormat.fromJson(call("GET", "$API/files/$id?alt=media", token))
    }

    /** Tells Google that Purrdo no longer has access. Your backups stay in Drive. */
    suspend fun revoke(token: String) = withContext(Dispatchers.IO) {
        runCatching { call("POST", "https://oauth2.googleapis.com/revoke?token=${enc(token)}", null, ByteArray(0), "application/x-www-form-urlencoded") }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun call(method: String, url: String, token: String?, body: ByteArray? = null, type: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.doOutput = true
                if (type != null) c.setRequestProperty("Content-Type", type)
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() } ?: ""
            if (code !in 200..299) throw DriveError(code, "Drive answered $code")
            return text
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
