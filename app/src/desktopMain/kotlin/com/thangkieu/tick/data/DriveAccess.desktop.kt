package com.thangkieu.tick.data

import com.thangkieu.tick.platform.AppContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.awt.Desktop
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties

actual class DriveConsent internal constructor()

actual object DriveAccess {
    private class Fresh(val token: String, val until: Long)

    @Volatile private var fresh: Fresh? = null

    actual suspend fun authorize(context: AppContext, pick: Boolean): DriveAuth = withContext(Dispatchers.IO) {
        if (GoogleSignIn.client == null) return@withContext DriveAuth.Failed("Google Drive isn't set up in this copy of Purrdo yet.")
        val kept = keptFile(context).takeIf { it.exists() }?.readText()
        if (pick || kept == null) return@withContext DriveAuth.NeedsYou(DriveConsent())
        fresh?.takeIf { it.until > System.currentTimeMillis() }?.let { return@withContext DriveAuth.Token(it.token) }
        try {
            DriveAuth.Token(remember(context, GoogleSignIn.token(mapOf("grant_type" to "refresh_token", "refresh_token" to kept))))
        } catch (e: GoogleRefused) {
            // You took the permission back, or it ran out.
            if (e.reason == "invalid_grant") {
                keptFile(context).delete()
                DriveAuth.NeedsYou(DriveConsent())
            } else DriveAuth.Failed("Purrdo couldn't connect to Google Drive (${e.reason}).")
        } catch (e: IOException) {
            DriveAuth.Failed("Purrdo couldn't reach Google. Check your connection and try again.")
        }
    }

    actual suspend fun forget(context: AppContext, token: String) {
        if (fresh?.token == token) fresh = null
    }

    actual suspend fun disconnect(context: AppContext) {
        fresh = null
        withContext(Dispatchers.IO) { keptFile(context).delete() }
    }

    /** Keeps what Google sent and answers with the token to use now. */
    internal fun remember(context: AppContext, answer: JSONObject): String {
        val token = answer.getString("access_token")
        fresh = Fresh(token, System.currentTimeMillis() + (answer.optLong("expires_in", 3600) - 60) * 1000)
        answer.optString("refresh_token").ifBlank { null }?.let { save(keptFile(context), it) }
        return token
    }

    private fun keptFile(context: AppContext) = File(context.folder, "google-drive")

    /** Only you can read this file on this computer. */
    private fun save(file: File, text: String) {
        file.delete()
        Files.createFile(file.toPath(), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
        file.writeText(text)
    }
}

internal class GoogleRefused(val reason: String) : IOException(reason)

/** Google's sign-in for apps on a computer: your browser asks you, then hands the answer to Purrdo on this same computer. */
internal object GoogleSignIn {
    class Client(val id: String, val secret: String)

    /** Purrdo's own name at Google, put in when the app is built. Null in a build without it. */
    val client: Client? by lazy {
        val p = Properties()
        GoogleSignIn::class.java.getResourceAsStream("/google-client.properties")?.use { p.load(it) }
        val id = p.getProperty("id").orEmpty()
        if (id.isBlank()) null else Client(id, p.getProperty("secret").orEmpty())
    }

    private const val WAIT_MILLIS = 180_000

    suspend fun ask(context: AppContext): DriveAuth = runInterruptible(Dispatchers.IO) {
        try {
            ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { door ->
                val back = "http://127.0.0.1:${door.localPort}"
                val proof = random()
                val state = random()
                val page = "https://accounts.google.com/o/oauth2/v2/auth?" + form(
                    mapOf(
                        "client_id" to client!!.id, "redirect_uri" to back, "response_type" to "code", "scope" to DriveBackup.SCOPE,
                        "code_challenge" to challenge(proof), "code_challenge_method" to "S256", "state" to state,
                        "access_type" to "offline", "prompt" to "select_account consent",
                    ),
                )
                Desktop.getDesktop().browse(URI(page))
                val answer = waitForAnswer(door, state)
                val code = answer["code"] ?: return@runInterruptible DriveAuth.Failed("Google Drive isn't connected.")
                val got = token(mapOf("grant_type" to "authorization_code", "code" to code, "code_verifier" to proof, "redirect_uri" to back))
                // Google lets you untick Drive on its page.
                if (DriveBackup.SCOPE !in got.optString("scope").split(' ')) return@runInterruptible DriveAuth.Failed("Google didn't give Purrdo access to Drive. Try again.")
                DriveAuth.Token(DriveAccess.remember(context, got))
            }
        } catch (e: SocketTimeoutException) {
            DriveAuth.Failed("Google Drive isn't connected.")
        } catch (e: GoogleRefused) {
            DriveAuth.Failed("Purrdo couldn't connect to Google Drive (${e.reason}).")
        } catch (e: IOException) {
            DriveAuth.Failed("Purrdo couldn't reach Google. Check your connection and try again.")
        }
    }

    /** Waits for the browser to come back with [state], so nothing else on this computer can answer in its place. */
    internal fun waitForAnswer(door: ServerSocket, state: String): Map<String, String> {
        val end = System.currentTimeMillis() + WAIT_MILLIS
        while (true) {
            door.soTimeout = (end - System.currentTimeMillis()).toInt().coerceAtLeast(1)
            door.accept().use { visitor ->
                visitor.soTimeout = 5000
                val line = runCatching { visitor.getInputStream().bufferedReader().readLine() }.getOrNull().orEmpty()
                val answer = queryOf(line.split(' ').getOrElse(1) { "" })
                val ours = answer["state"] == state
                val text = when {
                    !ours -> "Nothing here."
                    "code" in answer -> "Purrdo has its answer. You can close this page and go back to Purrdo."
                    else -> "Purrdo isn't connected. You can close this page."
                }
                val body = "<!doctype html><meta charset=utf-8><title>Purrdo</title><p style=\"font:18px system-ui;margin:4em;text-align:center\">$text</p>".toByteArray()
                runCatching {
                    visitor.getOutputStream().apply {
                        write("HTTP/1.1 ${if (ours) "200 OK" else "404 Not Found"}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                        flush()
                    }
                }
                if (ours) return answer
            }
        }
    }

    private fun queryOf(path: String): Map<String, String> = path.substringAfter('?', "").split('&').filter { '=' in it }
        .associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    fun token(ask: Map<String, String>): JSONObject {
        val c = URI("https://oauth2.googleapis.com/token").toURL().openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(form(ask + mapOf("client_id" to client!!.id, "client_secret" to client!!.secret)).toByteArray()) }
            val ok = c.responseCode in 200..299
            val text = (if (ok) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            val answer = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            if (!ok) throw GoogleRefused(answer.optString("error").ifBlank { "code ${c.responseCode}" })
            return answer
        } finally {
            c.disconnect()
        }
    }

    private fun form(values: Map<String, String>) = values.entries.joinToString("&") { (k, v) -> "$k=" + URLEncoder.encode(v, "UTF-8") }

    private fun random() = encode(ByteArray(32).also { SecureRandom().nextBytes(it) })

    internal fun challenge(proof: String) = encode(MessageDigest.getInstance("SHA-256").digest(proof.toByteArray()))

    private fun encode(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
