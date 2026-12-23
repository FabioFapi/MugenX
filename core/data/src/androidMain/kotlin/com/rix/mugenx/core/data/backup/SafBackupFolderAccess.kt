package com.rix.mugenx.core.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import okio.IOException

/** Backup folder chosen through the Storage Access Framework (tree uri with a persisted permission). */
class SafBackupFolderAccess(private val context: Context) : BackupFolderAccess {
    private val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    override fun takePermission(folder: String) {
        context.contentResolver.takePersistableUriPermission(Uri.parse(folder), flags)
    }

    override fun releasePermission(folder: String) {
        context.contentResolver.releasePersistableUriPermission(Uri.parse(folder), flags)
    }

    override fun write(folder: String, name: String, content: ByteArray) {
        val tree = Uri.parse(folder)
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val document = DocumentsContract.createDocument(resolver, parent, "application/json", name)
            ?: throw IOException("createDocument")
        resolver.openOutputStream(document, "wt")?.use { it.write(content) } ?: throw IOException("openOutputStream")
    }

    override fun list(folder: String): List<BackupFolderEntry> {
        val tree = Uri.parse(folder)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val entries = mutableListOf<BackupFolderEntry>()
        context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                entries += BackupFolderEntry(id, name)
            }
        }
        return entries
    }

    override fun delete(folder: String, entry: BackupFolderEntry) {
        DocumentsContract.deleteDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(Uri.parse(folder), entry.id))
    }
}
