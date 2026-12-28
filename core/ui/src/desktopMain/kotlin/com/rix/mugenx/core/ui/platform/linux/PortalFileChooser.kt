@file:Suppress("FunctionName")

package com.rix.mugenx.core.ui.platform.linux

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.common.linux.LinuxSessionBus
import java.io.File
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant

/**
 * The file dialogs of the Linux desktop (Plasma, GNOME...), asked to the FileChooser portal of
 * xdg-desktop-portal, which also lets a Flatpak reach the chosen file. The portal answers with a
 * signal on a request object: its path is known in advance from the token, so that the handler is
 * in place before the call. Method names are the D-Bus member names, hence the capitals.
 */
internal class PortalFileChooser(
    private val bus: DBusConnection,
    private val service: String = PORTAL,
) {
    sealed interface Result {
        data class Picked(val file: File) : Result
        data object Cancelled : Result
        data object Unavailable : Result
    }

    suspend fun open(title: String, extensions: List<String>, parent: String): Result =
        ask({ options -> OpenFile(parent, title, options) }, filterOptions(extensions))

    suspend fun save(title: String, suggestedName: String, parent: String): Result =
        ask({ options -> SaveFile(parent, title, options) }, mapOf("current_name" to Variant(suggestedName)))

    suspend fun folder(title: String, parent: String): Result =
        ask({ options -> OpenFile(parent, title, options) }, mapOf("directory" to Variant(true)))

    private suspend fun ask(
        call: FileChooserPortal.(Map<String, Variant<*>>) -> DBusPath,
        options: Map<String, Variant<*>>,
    ): Result = withContext(ioDispatcher) {
        val token = "mugenx_" + UUID.randomUUID().toString().replace("-", "")
        val sender = bus.uniqueName.removePrefix(":").replace('.', '_')
        var request = "$PORTAL_PATH/request/$sender/$token"
        val early = mutableMapOf<String, PortalRequest.Response>()
        val answer = CompletableDeferred<PortalRequest.Response>()
        try {
            bus.addSigHandler(PortalRequest.Response::class.java) { signal ->
                synchronized(early) {
                    if (signal.path == request) answer.complete(signal) else early[signal.path] = signal
                }
            }.use {
                val portal = bus.getRemoteObject(service, PORTAL_PATH, FileChooserPortal::class.java)
                val handle = portal.call(options + ("handle_token" to Variant(token))).path
                synchronized(early) {
                    request = handle
                    early[handle]?.let(answer::complete)
                }
                answer.await().toResult()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "file dialog of the desktop not available", e)
            Result.Unavailable
        }
    }

    private fun PortalRequest.Response.toResult(): Result {
        if (response.toInt() != 0) return Result.Cancelled
        val uri = (results["uris"]?.value as? Iterable<*>)?.firstOrNull()?.toString()
        return fileOf(uri)?.let(Result::Picked) ?: Result.Cancelled
    }

    companion object {
        private const val TAG = "PortalFileChooser"
        private const val PORTAL = "org.freedesktop.portal.Desktop"
        internal const val PORTAL_PATH = "/org/freedesktop/portal/desktop"

        fun ofSession(): PortalFileChooser? = LinuxSessionBus.connection?.let(::PortalFileChooser)

        internal fun fileOf(uri: String?): File? =
            uri?.let { runCatching { File(URI(it)) }.getOrNull() }

        internal fun globOf(extension: String): String =
            "*." + extension.map { if (it.isLetter()) "[${it.lowercase()}${it.uppercase()}]" else "$it" }.joinToString("")

        private fun filterOptions(extensions: List<String>): Map<String, Variant<*>> {
            if (extensions.isEmpty()) return emptyMap()
            val filter = FileFilter(
                extensions.joinToString(" ") { "*.$it" },
                extensions.map { FilePattern(UInt32(0), globOf(it)) },
            )
            return mapOf("filters" to Variant(listOf(filter), "a(sa(us))"))
        }
    }
}

@DBusInterfaceName("org.freedesktop.portal.FileChooser")
internal interface FileChooserPortal : DBusInterface {
    fun OpenFile(parentWindow: String, title: String, options: Map<String, Variant<*>>): DBusPath
    fun SaveFile(parentWindow: String, title: String, options: Map<String, Variant<*>>): DBusPath
}

@DBusInterfaceName("org.freedesktop.portal.Request")
internal interface PortalRequest : DBusInterface {
    class Response(path: String, @JvmField val response: UInt32, @JvmField val results: Map<String, Variant<*>>) :
        DBusSignal(path, response, results)
}

internal class FileFilter(
    @JvmField @field:Position(0) val name: String,
    @JvmField @field:Position(1) val patterns: List<FilePattern>,
) : Struct()

internal class FilePattern(
    @JvmField @field:Position(0) val kind: UInt32,
    @JvmField @field:Position(1) val pattern: String,
) : Struct()
