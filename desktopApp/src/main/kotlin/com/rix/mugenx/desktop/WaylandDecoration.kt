package com.rix.mugenx.desktop

import com.rix.mugenx.core.common.AppLog
import java.awt.Component
import java.awt.Window

/**
 * The frame that the compositor (Plasma) draws around a Wayland window. The Java runtime gives it
 * up when the window enters full screen and, on the way back, makes a new one without asking the
 * compositor for it: the window stays without a title bar. [restore] does the missing step on the
 * runtime's own objects, opened to the app in desktopApp/build.gradle.kts; with another runtime
 * it does nothing.
 */
internal object WaylandDecoration {
    /** False while the runtime has not left full screen yet: to be asked again shortly after. */
    fun restore(window: Window): Boolean = runCatching {
        val peer = Component::class.java.getDeclaredField("peer").apply { isAccessible = true }.get(window) ?: return true
        val decoration = peer.member("getDecoration").invoke(peer) ?: return true
        when (decoration.javaClass.simpleName) {
            "MinimalFrameDecoration" -> return (window as? java.awt.Frame)?.isUndecorated == true
            "ServerSideFrameDecoration" -> Unit
            else -> return true
        }
        val asked = decoration.javaClass.getDeclaredField("nativeDecorPtr").apply { isAccessible = true }.getLong(decoration)
        if (asked == 0L) {
            val native = peer.javaClass.hierarchy().firstNotNullOf { type -> type.declaredFields.firstOrNull { it.name == "nativePtr" } }
            native.isAccessible = true
            decoration.member("notifyNativeWindowCreated", Long::class.javaPrimitiveType!!).invoke(decoration, native.getLong(peer))
        }
        true
    }.getOrElse {
        AppLog.w("WaylandDecoration", "window frame not restored", it)
        true
    }

    private fun Any.member(name: String, vararg types: Class<*>) =
        javaClass.hierarchy().firstNotNullOf { type -> runCatching { type.getDeclaredMethod(name, *types) }.getOrNull() }
            .apply { isAccessible = true }

    private fun Class<*>.hierarchy(): Sequence<Class<*>> = generateSequence(this) { it.superclass }
}
