@file:Suppress("FunctionName")

package com.rix.mugenx.core.ui.platform.linux

import com.rix.mugenx.core.common.linux.LinuxSessionBus
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant

/** The portal dialogs against a stand-in portal on the session bus. Skipped without a session bus. */
class PortalFileChooserTest {
    private val bus = LinuxSessionBus.connection
    private val portalBus = bus?.let { DBusConnectionBuilder.forSessionBus().withShared(false).build() }
    private val service = "com.rix.mugenx.test.portal" + ProcessHandle.current().pid()

    @AfterTest
    fun close() {
        portalBus?.close()
    }

    private fun chooser(response: Int, uri: String?, wait: Long = 0): Pair<PortalFileChooser, StandInPortal>? {
        val client = bus ?: return null
        val server = portalBus ?: return null
        val portal = StandInPortal(server, client.uniqueName, response, uri, wait)
        server.exportObject(PortalFileChooser.PORTAL_PATH, portal)
        server.requestBusName(service)
        return PortalFileChooser(client, service) to portal
    }

    private fun <T> answer(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }

    @Test
    fun theChosenFileIsReturned() {
        val (chooser, portal) = chooser(0, "file:///tmp/La%20mia%20serie.srt", wait = 200) ?: return
        val result = answer { chooser.open("Open", listOf("srt", "vtt"), "") }
        assertEquals(PortalFileChooser.Result.Picked(File("/tmp/La mia serie.srt")), result)
        assertEquals("OpenFile", portal.calls.single().first)
        assertEquals("a(sa(us))", portal.calls.single().second.getValue("filters").sig)
    }

    @Test
    fun anAnswerThatComesBeforeTheReplyIsNotLost() {
        val (chooser, portal) = chooser(0, "file:///tmp/backup.json") ?: return
        val result = answer { chooser.save("Save", "backup.json", "") }
        assertEquals(PortalFileChooser.Result.Picked(File("/tmp/backup.json")), result)
        assertEquals("backup.json", portal.calls.single().second.getValue("current_name").value)
    }

    @Test
    fun aFolderIsAskedAsADirectory() {
        val (chooser, portal) = chooser(0, "file:///tmp") ?: return
        assertEquals(PortalFileChooser.Result.Picked(File("/tmp")), answer { chooser.folder("Folder", "") })
        assertEquals(true, portal.calls.single().second.getValue("directory").value)
    }

    @Test
    fun aClosedDialogIsNotAMissingPortal() {
        val (chooser, _) = chooser(1, null) ?: return
        assertEquals(PortalFileChooser.Result.Cancelled, answer { chooser.folder("Folder", "") })
    }

    @Test
    fun withoutAPortalTheCallerCanFallBack() {
        val client = bus ?: return
        val chooser = PortalFileChooser(client, "$service.missing")
        assertEquals(PortalFileChooser.Result.Unavailable, answer { chooser.folder("Folder", "") })
    }

    @Test
    fun extensionsMatchInAnyCase() {
        assertEquals("*.[sS][rR][tT]", PortalFileChooser.globOf("srt"))
        assertEquals("*.[mM][pP]4", PortalFileChooser.globOf("mp4"))
    }

    @Test
    fun onlyLocalFilesAreAccepted() {
        assertNull(PortalFileChooser.fileOf("https://example.org/a.srt"))
        assertNull(PortalFileChooser.fileOf(null))
    }
}

internal class StandInPortal(
    private val bus: DBusConnection,
    private val client: String,
    private val response: Int,
    private val uri: String?,
    private val wait: Long,
) : FileChooserPortal {
    val calls = CopyOnWriteArrayList<Pair<String, Map<String, Variant<*>>>>()

    override fun getObjectPath(): String = PortalFileChooser.PORTAL_PATH

    override fun OpenFile(parentWindow: String, title: String, options: Map<String, Variant<*>>): DBusPath =
        answer("OpenFile", options)

    override fun SaveFile(parentWindow: String, title: String, options: Map<String, Variant<*>>): DBusPath =
        answer("SaveFile", options)

    private fun answer(method: String, options: Map<String, Variant<*>>): DBusPath {
        calls += method to options
        val sender = client.removePrefix(":").replace('.', '_')
        val path = "${PortalFileChooser.PORTAL_PATH}/request/$sender/${options.getValue("handle_token").value}"
        val results = uri?.let { mapOf("uris" to Variant(listOf(it), "as")) }.orEmpty()
        val signal = PortalRequest.Response(path, UInt32(response.toLong()), results)
        if (wait == 0L) {
            bus.sendMessage(signal)
        } else {
            Thread {
                Thread.sleep(wait)
                bus.sendMessage(signal)
            }.start()
        }
        return DBusPath(path)
    }
}
