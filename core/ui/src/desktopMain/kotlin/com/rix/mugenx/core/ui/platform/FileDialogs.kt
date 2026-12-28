package com.rix.mugenx.core.ui.platform

import androidx.compose.ui.awt.ComposeWindow
import com.rix.mugenx.core.ui.platform.linux.PortalFileChooser
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

/**
 * The system's file dialogs: on Linux the ones of the desktop environment, through its portal; on
 * Windows and macOS, and on a Linux desktop without a portal, the ones of AWT, or Swing where the
 * toolkit has none. One dialog at a time: a request made while one is open is ignored. Called on
 * the UI thread.
 */
internal object FileDialogs {
    private var open = false

    suspend fun openFile(title: String, extensions: List<String>): File? = single {
        fromPortal({ open(title, extensions, parentWindow()) }) {
            runCatching {
                val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
                    if (extensions.isNotEmpty()) {
                        setFilenameFilter { _, name -> extensions.any { name.endsWith(".$it", ignoreCase = true) } }
                    }
                    isVisible = true
                }
                dialog.files.firstOrNull()
            }.getOrElse {
                swing(title) {
                    if (extensions.isNotEmpty()) {
                        fileFilter = FileNameExtensionFilter(extensions.joinToString(" ") { "*.$it" }, *extensions.toTypedArray())
                    }
                }
            }
        }
    }

    suspend fun saveFile(title: String, suggestedName: String): File? = single {
        fromPortal({ save(title, suggestedName, parentWindow()) }) {
            runCatching {
                val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE).apply {
                    file = suggestedName
                    isVisible = true
                }
                dialog.file?.let { name -> dialog.directory?.let { File(it, name) } }
            }.getOrElse {
                swing(title, save = true) { selectedFile = File(suggestedName) }
            }
        }
    }

    suspend fun pickFolder(title: String): File? = single {
        fromPortal({ folder(title, parentWindow()) }) {
            swing(title) { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY }
        }
    }

    private suspend fun single(block: suspend () -> File?): File? {
        if (open) return null
        open = true
        return try {
            block()
        } finally {
            open = false
        }
    }

    private suspend fun fromPortal(
        ask: suspend PortalFileChooser.() -> PortalFileChooser.Result,
        otherwise: () -> File?,
    ): File? = when (val result = PortalFileChooser.ofSession()?.ask()) {
        is PortalFileChooser.Result.Picked -> result.file
        PortalFileChooser.Result.Cancelled -> null
        PortalFileChooser.Result.Unavailable, null -> otherwise()
    }

    private fun swing(title: String, save: Boolean = false, setup: JFileChooser.() -> Unit): File? {
        val chooser = JFileChooser().apply { dialogTitle = title }.apply(setup)
        val answer = if (save) chooser.showSaveDialog(null) else chooser.showOpenDialog(null)
        return if (answer == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }

    private fun parentWindow(): String {
        val window = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? ComposeWindow ?: return ""
        return "x11:" + window.windowHandle.toString(16)
    }
}
