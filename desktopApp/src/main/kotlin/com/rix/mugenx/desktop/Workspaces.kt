package com.rix.mugenx.desktop

import com.rix.mugenx.core.common.AppLog
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.NativeLongByReference
import com.sun.jna.ptr.PointerByReference
import java.awt.Window
import java.nio.file.Path

/**
 * Which windows of the app are on the workspace the user sees (macOS Spaces, Windows virtual
 * desktops, X11 desktops, Hyprland workspaces, Plasma desktops on Wayland). Java has no API for it,
 * so each system is asked. A Wayland window cannot place, raise or show itself either: where the app
 * has to ask for that after the window is open, [placePictureInPicture] (false: the window is not
 * there yet, to be asked again) and [goTo] do it.
 */
internal fun interface Workspaces {
    fun isOnCurrent(window: Window): Boolean?
    fun placePictureInPicture(window: Window): Boolean = true
    fun goTo(window: Window) = Unit
}

internal fun systemWorkspaces(cache: Path): Workspaces = runCatching {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    when {
        os.startsWith("mac") -> MacWorkspaces()
        os.startsWith("windows") -> WindowsWorkspaces()
        HyprlandSocket.available -> HyprlandWorkspaces()
        LinuxToolkit.isWayland -> KWinWorkspaces.start(cache) ?: Workspaces { null }
        else -> X11Workspaces()
    }
}.getOrElse {
    AppLog.w(TAG, "workspaces not available", it)
    Workspaces { null }
}

private const val TAG = "Workspaces"

private class MacWorkspaces : Workspaces {
    private interface CoreGraphics : Library {
        fun CGWindowListCopyWindowInfo(option: Int, relativeToWindow: Int): Pointer?
    }

    private interface CoreFoundation : Library {
        fun CFArrayGetCount(array: Pointer): NativeLong
        fun CFArrayGetValueAtIndex(array: Pointer, index: NativeLong): Pointer
        fun CFDictionaryGetValue(dictionary: Pointer, key: Pointer): Pointer?
        fun CFNumberGetValue(number: Pointer, type: Int, value: IntByReference): Byte
        fun CFStringCreateWithCString(allocator: Pointer?, text: String, encoding: Int): Pointer
        fun CFRelease(value: Pointer)
    }

    private val graphics = Native.load("CoreGraphics", CoreGraphics::class.java)
    private val foundation = Native.load("CoreFoundation", CoreFoundation::class.java)
    private val ownerKey = key("kCGWindowOwnerPID")
    private val layerKey = key("kCGWindowLayer")
    private val pid = ProcessHandle.current().pid().toInt()

    private fun key(name: String) = foundation.CFStringCreateWithCString(null, name, UTF8)

    private fun Pointer.number(key: Pointer): Int? {
        val number = foundation.CFDictionaryGetValue(this, key) ?: return null
        val value = IntByReference()
        if (foundation.CFNumberGetValue(number, SINT32, value).toInt() == 0) return null
        return value.value
    }

    override fun isOnCurrent(window: Window): Boolean? {
        val list = graphics.CGWindowListCopyWindowInfo(ON_SCREEN_ONLY, 0) ?: return null
        return try {
            (0 until foundation.CFArrayGetCount(list).toLong()).any { index ->
                val info = foundation.CFArrayGetValueAtIndex(list, NativeLong(index))
                info.number(ownerKey) == pid && info.number(layerKey) == NORMAL_LAYER
            }
        } finally {
            foundation.CFRelease(list)
        }
    }

    private companion object {
        const val ON_SCREEN_ONLY = 1
        const val NORMAL_LAYER = 0
        const val SINT32 = 3
        const val UTF8 = 0x08000100
    }
}

private class WindowsWorkspaces : Workspaces {
    private interface Dwm : Library {
        fun DwmGetWindowAttribute(window: Pointer, attribute: Int, value: IntByReference, size: Int): Int
    }

    private val dwm = Native.load("dwmapi", Dwm::class.java)

    override fun isOnCurrent(window: Window): Boolean? {
        if (!window.isDisplayable) return null
        val cloaked = IntByReference()
        val result = dwm.DwmGetWindowAttribute(Native.getWindowPointer(window), DWMWA_CLOAKED, cloaked, Int.SIZE_BYTES)
        return if (result == 0) cloaked.value == 0 else null
    }

    private companion object {
        const val DWMWA_CLOAKED = 14
    }
}

private class X11Workspaces : Workspaces {
    private interface X11 : Library {
        fun XOpenDisplay(name: String?): Pointer?
        fun XDefaultRootWindow(display: Pointer): NativeLong
        fun XInternAtom(display: Pointer, name: String, onlyIfExists: Int): NativeLong
        fun XFree(data: Pointer): Int
        fun XGetWindowProperty(
            display: Pointer, window: NativeLong, property: NativeLong, offset: NativeLong, length: NativeLong,
            delete: Int, requestedType: NativeLong, type: NativeLongByReference, format: IntByReference,
            items: NativeLongByReference, bytesAfter: NativeLongByReference, data: PointerByReference,
        ): Int
    }

    private val x11 = Native.load("X11", X11::class.java)
    private val display = x11.XOpenDisplay(null) ?: error("no X display")
    private val root = x11.XDefaultRootWindow(display)
    private val currentDesktop = x11.XInternAtom(display, "_NET_CURRENT_DESKTOP", 0)
    private val windowDesktop = x11.XInternAtom(display, "_NET_WM_DESKTOP", 0)

    private fun cardinal(window: NativeLong, property: NativeLong): Long? {
        val type = NativeLongByReference()
        val format = IntByReference()
        val items = NativeLongByReference()
        val after = NativeLongByReference()
        val data = PointerByReference()
        val status = x11.XGetWindowProperty(
            display, window, property, NativeLong(0), NativeLong(1), 0, NativeLong(ANY_TYPE),
            type, format, items, after, data,
        )
        val pointer = data.value
        if (status != 0 || pointer == null) return null
        val value = if (format.value == 32 && items.value.toLong() > 0) pointer.getNativeLong(0).toLong() else null
        x11.XFree(pointer)
        return value
    }

    override fun isOnCurrent(window: Window): Boolean? {
        if (!window.isDisplayable) return null
        val current = cardinal(root, currentDesktop) ?: return null
        val own = cardinal(NativeLong(Native.getWindowID(window)), windowDesktop) ?: return null
        return own and ALL_DESKTOPS == ALL_DESKTOPS || own == current
    }

    private companion object {
        const val ANY_TYPE = 0L
        const val ALL_DESKTOPS = 0xFFFFFFFFL
    }
}
