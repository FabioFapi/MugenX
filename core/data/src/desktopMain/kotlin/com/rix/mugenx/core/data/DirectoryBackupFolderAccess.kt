package com.rix.mugenx.core.data

import com.rix.mugenx.core.data.backup.BackupFolderAccess
import com.rix.mugenx.core.data.backup.BackupFolderEntry
import java.io.File

/** Backup folder on desktop: a plain directory path. */
class DirectoryBackupFolderAccess : BackupFolderAccess {
    override fun takePermission(folder: String) {
        File(folder).mkdirs()
    }

    override fun releasePermission(folder: String) = Unit

    override fun write(folder: String, name: String, content: ByteArray) {
        File(folder).apply { mkdirs() }.resolve(name).writeBytes(content)
    }

    override fun list(folder: String): List<BackupFolderEntry> =
        File(folder).listFiles().orEmpty().filter { it.isFile }.map { BackupFolderEntry(it.absolutePath, it.name) }

    override fun delete(folder: String, entry: BackupFolderEntry) {
        File(entry.id).delete()
    }
}
