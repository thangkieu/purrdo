package com.thangkieu.tick.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.OutputStream

/** Reading and writing backup files: one you pick, the weekly folder, and the safety copy made before a restore. */
actual object BackupFiles {
    private const val KEEP = 5

    actual fun safetyFile(context: Context) = File(context.filesDir, "before-restore.json")

    actual fun pickedFile(context: Context) = File(context.cacheDir, "backup-to-restore")

    actual fun write(context: Context, place: String, save: (OutputStream) -> Unit): Boolean = runCatching {
        context.contentResolver.openOutputStream(Uri.parse(place), "wt")?.use(save) != null
    }.getOrDefault(false)

    actual fun fetch(context: Context, place: String): File? =
        copyPicked({ context.contentResolver.openInputStream(Uri.parse(place))!! }, pickedFile(context))

    private const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    actual fun keepFolder(context: Context, folder: String) {
        runCatching { context.contentResolver.takePersistableUriPermission(Uri.parse(folder), READ_WRITE) }
    }

    actual fun releaseFolder(context: Context, folder: String) {
        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(folder), READ_WRITE) }
    }

    /** Saves a new file into the weekly folder and removes the oldest so only the last five stay. */
    actual fun writeToFolder(context: Context, folder: String, name: String, save: (OutputStream) -> Unit): Boolean = runCatching {
        val tree = Uri.parse(folder)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val doc = DocumentsContract.createDocument(context.contentResolver, parent, BackupPack.TYPE, name) ?: return false
        if (!write(context, doc.toString(), save)) {
            // Half a backup would take the place of a good one.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, doc) }
            return false
        }
        prune(context, tree)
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
