package com.rix.mugenx.desktop

import java.awt.Dialog
import java.awt.Frame
import java.awt.Window
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Read-only questions to Hyprland, on its socket: they do not depend on the user's config. */
internal object HyprlandSocket {
    private val path: Path? by lazy {
        val signature = System.getenv("HYPRLAND_INSTANCE_SIGNATURE")?.takeIf { it.isNotEmpty() } ?: return@lazy null
        val runtime = System.getenv("XDG_RUNTIME_DIR")
        listOfNotNull(
            runtime?.let { Path.of(it, "hypr", signature, ".socket.sock") },
            Path.of("/tmp/hypr", signature, ".socket.sock"),
        ).firstOrNull(Files::exists)
    }

    val available: Boolean get() = path != null

    fun request(command: String): String? {
        val socket = path ?: return null
        return SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
            channel.connect(UnixDomainSocketAddress.of(socket))
            channel.write(ByteBuffer.wrap(command.toByteArray()))
            Channels.newInputStream(channel).readBytes().decodeToString()
        }
    }
}

internal class HyprlandWorkspaces : Workspaces {
    private val pid = ProcessHandle.current().pid()

    override fun isOnCurrent(window: Window): Boolean? = runCatching {
        val title = when (window) {
            is Frame -> window.title
            is Dialog -> window.title
            else -> return null
        }
        val clients = HyprlandSocket.request("j/clients") ?: return null
        val monitors = HyprlandSocket.request("j/monitors") ?: return null
        hyprlandShows(clients, monitors, pid, title)
    }.getOrNull()
}

internal fun hyprlandShows(clients: String, monitors: String, pid: Long, title: String): Boolean? {
    fun JsonObject.text(key: String) = get(key)?.jsonPrimitive?.content
    fun JsonObject.workspace(key: String) = get(key)?.jsonObject?.text("name")?.takeIf { it.isNotEmpty() }
    val window = Json.parseToJsonElement(clients).jsonArray.map { it.jsonObject }
        .firstOrNull { it.text("pid") == pid.toString() && it.text("title") == title && it.text("mapped") != "false" }
        ?: return null
    val workspace = window.workspace("workspace") ?: return null
    return Json.parseToJsonElement(monitors).jsonArray.map { it.jsonObject }
        .any { it.workspace("activeWorkspace") == workspace || it.workspace("specialWorkspace") == workspace }
}
