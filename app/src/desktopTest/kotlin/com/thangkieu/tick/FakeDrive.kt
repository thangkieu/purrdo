package com.thangkieu.tick

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.net.URLDecoder
import java.net.URLStreamHandler
import java.security.MessageDigest
import java.time.Instant

/** Stands in for Google Drive: answers the requests Purrdo makes, and keeps the files in memory. */
object FakeDrive {
    class Stored(val id: String, val meta: JSONObject, var body: ByteArray, val at: Long) {
        val name: String get() = meta.getString("name")
        val isFolder get() = meta.getString("mimeType").endsWith(".folder")
        fun label(key: String): String? = meta.optJSONObject("appProperties")?.optString(key)?.ifBlank { null }
    }

    val files = linkedMapOf<String, Stored>()
    private val coming = mutableMapOf<String, JSONObject>()
    private var count = 0

    val syncFiles get() = files.values.filter { it.label("kind") == "sync" }

    init {
        // Java allows this once, for the whole test run. Everything but https stays as it was.
        URL.setURLStreamHandlerFactory { kind ->
            if (kind != "https") null else object : URLStreamHandler() {
                override fun openConnection(u: URL) = Request(u)
                override fun openConnection(u: URL, p: Proxy) = Request(u)
            }
        }
    }

    fun clear() {
        files.clear()
        coming.clear()
    }

    private fun keep(meta: JSONObject, body: ByteArray): JSONObject {
        val id = "file${++count}"
        files[id] = Stored(id, meta, body, count.toLong())
        return JSONObject().put("id", id)
    }

    private fun describe(f: Stored) = JSONObject(f.meta.toString())
        .put("id", f.id)
        .put("createdTime", Instant.ofEpochSecond(f.at).toString())
        .put("md5Checksum", MessageDigest.getInstance("MD5").digest(f.body).joinToString("") { "%02x".format(it) })

    private fun find(url: String): JSONObject {
        val q = URLDecoder.decode(url.substringAfter("q=").substringBefore('&'), "UTF-8")
        val found = files.values.filter { f ->
            when {
                "key='kind'" in q -> f.label("kind") == "sync"
                "in parents" in q -> !f.isFolder && f.meta.optJSONArray("parents")?.getString(0) == q.split("'")[1]
                else -> f.isFolder
            }
        }
        // A page at a time, as Drive does.
        val from = url.substringAfter("pageToken=", "0").toInt()
        val sorted = if ("desc" in url) found.sortedByDescending { it.at } else found.sortedBy { it.at }
        val answer = JSONObject().put("files", JSONArray(sorted.drop(from).take(PAGE).map(::describe)))
        return if (from + PAGE < found.size) answer.put("nextPageToken", "${from + PAGE}") else answer
    }

    private const val PAGE = 4

    private class Request(url: URL) : HttpURLConnection(url) {
        private val sent = ByteArrayOutputStream()
        private var address: String? = null
        private val answer: ByteArray by lazy { answer() }

        private fun answer(): ByteArray {
            val u = url.toString()
            val id = url.path.substringAfterLast('/')
            val body = sent.toByteArray()
            return when {
                requestMethod == "PUT" -> keep(coming.remove(u.substringAfter("session="))!!, body)
                requestMethod == "DELETE" -> { files.remove(id); JSONObject() }
                "uploadType=resumable" in u -> {
                    val session = "${++count}"
                    coming[session] = JSONObject(body.decodeToString())
                    address = "https://www.googleapis.com/upload?session=$session"
                    JSONObject()
                }
                "uploadType=multipart" in u -> {
                    val (_, meta, content) = body.decodeToString().split("\r\n\r\n").map { it.substringBefore("\r\n--") }
                    keep(JSONObject(meta), content.toByteArray())
                }
                "uploadType=media" in u -> { files.getValue(id).body = body; JSONObject() }
                "alt=media" in u -> return files.getValue(id).body
                requestMethod == "POST" -> keep(JSONObject(body.decodeToString()), ByteArray(0))
                url.path.endsWith("/about") -> JSONObject().put("user", JSONObject().put("emailAddress", "me@example.com"))
                else -> find(u)
            }.toString().toByteArray()
        }

        override fun getOutputStream() = sent
        override fun getResponseCode(): Int { answer; return 200 }
        override fun getInputStream() = ByteArrayInputStream(answer)
        override fun getHeaderField(name: String?) = if (name == "Location") address else null
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
    }
}
