package com.thangkieu.tick.data

import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * A backup as one zip file: backup.json with your tasks, lists and settings, and your photos and videos beside it.
 * Backups from before were only the JSON, and still open.
 */
object BackupPack {
    const val TYPE = "application/zip"
    private const val JSON = "backup.json"

    /** Where the pictures live on this phone, by a photo's id. */
    class CoverFiles(val photo: (String) -> File, val video: (String) -> File)

    private fun photoName(id: String) = "covers/$id.jpg"
    private fun videoName(id: String) = "covers/$id.mp4"

    /**
     * Writes a backup and closes [out]. Up to 12 videos of 15 MB each make a big file, so copies Purrdo makes by itself
     * go without [videos] and keep each one's still picture.
     */
    fun write(out: OutputStream, data: BackupData, files: CoverFiles, videos: Boolean) {
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(JSON))
            zip.write(BackupFormat.toJson(data).toByteArray())
            zip.closeEntry()
            // Photos and videos are already as small as they get.
            zip.setLevel(Deflater.NO_COMPRESSION)
            fun add(name: String, file: File) {
                if (!file.exists()) return
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            data.covers?.list?.forEach { ref ->
                add(photoName(ref.id), files.photo(ref.id))
                if (videos && ref.id in data.covers.videos) add(videoName(ref.id), files.video(ref.id))
            }
        }
    }

    /** Reads a backup, new or old. Null when it isn't one. The pictures stay in [file] until [unpack]. */
    fun read(file: File, files: CoverFiles): BackupData? = runCatching {
        val zipped = file.inputStream().use { it.read() == 'P'.code && it.read() == 'K'.code }
        if (!zipped) return BackupFormat.fromJson(file.readText())
        ZipFile(file).use { zip ->
            val data = BackupFormat.fromJson(zip.getInputStream(zip.getEntry(JSON)).use { it.readBytes().decodeToString() }) ?: return null
            val covers = data.covers?.let { c ->
                c.copy(stills = c.videos.count { zip.getEntry(videoName(it)) == null && !files.video(it).exists() })
            }
            data.copy(covers = covers, pack = file)
        }
    }.getOrNull()

    /**
     * Copies a backup's photos and videos into Purrdo and returns what to show from them. Nothing already on the phone
     * is replaced, so going back stays possible. Throws, leaving nothing behind, when a file can't be copied.
     */
    fun unpack(data: BackupData, files: CoverFiles, now: Long): Covers? {
        val covers = data.covers ?: return null
        val pack = data.pack ?: return covers.copy(list = covers.list.filter { files.photo(it.id).exists() })
        val made = mutableListOf<File>()
        try {
            ZipFile(pack).use { zip ->
                fun copy(entry: ZipEntry, to: File) {
                    to.parentFile?.mkdirs()
                    val part = File(to.path + ".part")
                    made += part
                    zip.getInputStream(entry).use { from -> part.outputStream().use { from.copyTo(it) } }
                    made += to
                    check(part.renameTo(to)) { "Couldn't keep ${to.name}" }
                }
                var shown = covers.shown
                val list = covers.list.mapIndexedNotNull { i, ref ->
                    val photo = zip.getEntry(photoName(ref.id))
                    val here = files.photo(ref.id)
                    // An id is the time a photo was added, except for the first photo of old versions: that has the same id on every phone.
                    val id = if (ref.id == Photos.FIRST_ID && photo != null && here.exists() && crc(here) != photo.crc) "${now + i}" else ref.id
                    if (!files.photo(id).exists()) copy(photo ?: return@mapIndexedNotNull null, files.photo(id))
                    val video = zip.getEntry(videoName(ref.id))
                    if (video != null && !files.video(id).exists()) copy(video, files.video(id))
                    if (shown == ref.id) shown = id
                    ref.copy(id = id)
                }
                return covers.copy(list = list, shown = shown)
            }
        } catch (e: Exception) {
            made.forEach { it.delete() }
            throw e
        }
    }

    private fun crc(file: File): Long = CRC32().also { sum ->
        file.inputStream().use { from ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = from.read(buf)
                if (n < 0) break
                sum.update(buf, 0, n)
            }
        }
    }.value
}
