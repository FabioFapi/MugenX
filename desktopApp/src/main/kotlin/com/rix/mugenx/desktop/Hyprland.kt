package com.rix.mugenx.desktop

import com.rix.mugenx.core.common.AppLog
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
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Hyprland, asked on its socket. The questions do not depend on the user's config; the commands do:
 * with a Lua config they are Lua, otherwise the classic ones, so both are tried. They are only given
 * to the app's own Wayland windows: picture-in-picture floats, on every workspace, in the bottom
 * right corner of its monitor, inside the space that the bars leave free ("reserved": left, top,
 * right, bottom), and the keyboard goes back to the window that had it.
 */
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

    override fun isOnCurrent(window: Window): Boolean? = asked { clients, monitors ->
        hyprlandShows(clients, monitors, pid, window.titleText ?: return null)
    }

    override fun placePictureInPicture(window: Window): Boolean {
        if (!LinuxToolkit.isWayland) return true
        val corner = asked { clients, monitors ->
            hyprlandCorner(clients, monitors, pid, window.titleText ?: return true, window.width, window.height)
        } ?: return false
        hyprlandPlacing(corner).forEach(::dispatch)
        giveFocusBack(corner.address)
        return true
    }

    override fun goTo(window: Window) {
        val address = asked { clients, _ -> hyprlandWindow(clients, pid, window.titleText ?: return)?.text("address") } ?: return
        focus(address)
    }

    private fun giveFocusBack(pictureInPicture: String) {
        val previous = asked { clients, monitors -> hyprlandTypingBefore(clients, monitors, pictureInPicture) } ?: return
        val pointer = HyprlandSocket.request("cursorpos")?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
        focus(previous)
        if (pointer.size == 2) {
            val (x, y) = pointer
            dispatch(HyprlandDispatch("cursor.move({ x = $x, y = $y })", "movecursor $x $y"))
        }
    }

    private fun focus(address: String) =
        dispatch(HyprlandDispatch("focus({ window = 'address:$address' })", "focuswindow address:$address"))

    private fun dispatch(command: HyprlandDispatch) {
        runCatching {
            if (HyprlandSocket.request("dispatch hl.dsp.${command.lua}")?.trim() != "ok") {
                HyprlandSocket.request("dispatch ${command.classic}")
            }
        }.onFailure { AppLog.w("Hyprland", "window not arranged", it) }
    }

    private inline fun <T> asked(answer: (clients: String, monitors: String) -> T?): T? = runCatching {
        val clients = HyprlandSocket.request("j/clients") ?: return null
        val monitors = HyprlandSocket.request("j/monitors") ?: return null
        answer(clients, monitors)
    }.getOrNull()

    private val Window.titleText: String?
        get() = when (this) {
            is Frame -> title
            is Dialog -> title
            else -> null
        }
}

internal data class HyprlandDispatch(val lua: String, val classic: String)

internal data class HyprlandCorner(val address: String, val pinned: Boolean, val x: Int, val y: Int, val width: Int, val height: Int)

internal fun hyprlandPlacing(corner: HyprlandCorner): List<HyprlandDispatch> = with(corner) {
    val window = "window = 'address:$address'"
    listOfNotNull(
        HyprlandDispatch("window.float({ action = 'enable', $window })", "setfloating address:$address"),
        HyprlandDispatch("window.resize({ x = $width, y = $height, $window })", "resizewindowpixel exact $width $height,address:$address"),
        HyprlandDispatch("window.move({ x = $x, y = $y, $window })", "movewindowpixel exact $x $y,address:$address"),
        HyprlandDispatch("window.pin({ action = 'enable', $window })", "pin address:$address").takeIf { !pinned },
    )
}

internal fun hyprlandCorner(clients: String, monitors: String, pid: Long, title: String, width: Int, height: Int): HyprlandCorner? {
    val window = hyprlandWindow(clients, pid, title) ?: return null
    val monitor = Json.parseToJsonElement(monitors).jsonArray.map { it.jsonObject }
        .firstOrNull { it.text("id") == window.text("monitor") } ?: return null
    fun of(key: String) = monitor.getValue(key).jsonPrimitive.double
    val sideways = monitor.text("transform")?.toIntOrNull()?.rem(2) == 1
    val reserved = monitor["reserved"]?.jsonArray?.map { it.jsonPrimitive.int } ?: listOf(0, 0, 0, 0)
    val right = of("x") + of(if (sideways) "height" else "width") / of("scale") - reserved[2]
    val bottom = of("y") + of(if (sideways) "width" else "height") / of("scale") - reserved[3]
    return HyprlandCorner(
        address = window.text("address") ?: return null,
        pinned = window.text("pinned") == "true",
        x = right.toInt() - width - PIP_MARGIN,
        y = bottom.toInt() - height - PIP_MARGIN,
        width = width,
        height = height,
    )
}

internal fun hyprlandTypingBefore(clients: String, monitors: String, pictureInPicture: String): String? {
    val windows = Json.parseToJsonElement(clients).jsonArray.map { it.jsonObject }
    if (windows.none { it.text("address") == pictureInPicture && it.text("focusHistoryID") == "0" }) return null
    return windows.firstOrNull { it.text("focusHistoryID") == "1" }
        ?.takeIf { it.isShownOn(monitors) == true }
        ?.text("address")
}

internal fun hyprlandShows(clients: String, monitors: String, pid: Long, title: String): Boolean? =
    hyprlandWindow(clients, pid, title)?.isShownOn(monitors)

private fun JsonObject.isShownOn(monitors: String): Boolean? {
    val workspace = workspace("workspace") ?: return null
    return Json.parseToJsonElement(monitors).jsonArray.map { it.jsonObject }
        .any { it.workspace("activeWorkspace") == workspace || it.workspace("specialWorkspace") == workspace }
}

private fun JsonObject.workspace(key: String): String? = get(key)?.jsonObject?.text("name")?.takeIf { it.isNotEmpty() }

private fun hyprlandWindow(clients: String, pid: Long, title: String): JsonObject? =
    Json.parseToJsonElement(clients).jsonArray.map { it.jsonObject }
        .firstOrNull { it.text("pid") == pid.toString() && it.text("title") == title && it.text("mapped") != "false" }

private fun JsonObject.text(key: String): String? = get(key)?.jsonPrimitive?.content
