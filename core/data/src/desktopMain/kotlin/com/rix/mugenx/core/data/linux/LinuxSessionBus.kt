package com.rix.mugenx.core.data.linux

import com.rix.mugenx.core.common.AppLog
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBus

/**
 * The session D-Bus of a Linux desktop, opened once. Null off Linux or when there is no session
 * bus (a bare X session, a container without the socket).
 */
object LinuxSessionBus {
    val connection: DBusConnection? by lazy {
        if (!System.getProperty("os.name").orEmpty().lowercase().contains("linux")) return@lazy null
        runCatching { DBusConnectionBuilder.forSessionBus().withShared(false).build() }
            .onFailure { AppLog.w(TAG, "session D-Bus unavailable", it) }
            .getOrNull()
    }

    internal fun hasOwner(name: String): Boolean = runCatching {
        val bus = connection ?: return false
        bus.getRemoteObject("org.freedesktop.DBus", "/org/freedesktop/DBus", DBus::class.java).NameHasOwner(name)
    }.getOrDefault(false)

    private const val TAG = "LinuxSessionBus"
}
