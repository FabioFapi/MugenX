@file:Suppress("FunctionName", "unused")

package com.rix.mugenx.core.data.linux

import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.Tuple
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant

/*
 * D-Bus interfaces of the Linux tray icon. Method names are the D-Bus member names, hence the
 * capitals. Specs: StatusNotifierItem (freedesktop.org, KDE names) and com.canonical.dbusmenu.
 */

@DBusInterfaceName("org.kde.StatusNotifierItem")
interface StatusNotifierItem : DBusInterface {
    fun Activate(x: Int, y: Int)
    fun SecondaryActivate(x: Int, y: Int)
    fun ContextMenu(x: Int, y: Int)
    fun Scroll(delta: Int, orientation: String)
}

@DBusInterfaceName("org.kde.StatusNotifierWatcher")
interface StatusNotifierWatcher : DBusInterface {
    fun RegisterStatusNotifierItem(service: String)
}

@DBusInterfaceName("com.canonical.dbusmenu")
interface DBusMenu : DBusInterface {
    fun GetLayout(parentId: Int, recursionDepth: Int, propertyNames: List<String>): DBusReply<UInt32, MenuLayout>
    fun GetGroupProperties(ids: List<Int>, propertyNames: List<String>): List<MenuItemProperties>
    fun GetProperty(id: Int, name: String): Variant<*>
    fun Event(id: Int, eventId: String, data: Variant<*>, timestamp: UInt32)
    fun EventGroup(events: List<MenuEvent>): List<Int>
    fun AboutToShow(id: Int): Boolean
    fun AboutToShowGroup(ids: List<Int>): DBusReply<List<Int>, List<Int>>

    class LayoutUpdated(path: String, @JvmField val revision: UInt32, @JvmField val parent: Int) :
        DBusSignal(path, revision, parent)
}

@DBusInterfaceName("org.freedesktop.Notifications")
interface Notifications : DBusInterface {
    fun Notify(
        appName: String,
        replacesId: UInt32,
        appIcon: String,
        summary: String,
        body: String,
        actions: List<String>,
        hints: Map<String, Variant<*>>,
        expireTimeout: Int,
    ): UInt32
}

class IconPixmap(
    @JvmField @field:Position(0) val width: Int,
    @JvmField @field:Position(1) val height: Int,
    @JvmField @field:Position(2) val pixels: ByteArray,
) : Struct()

class MenuLayout(
    @JvmField @field:Position(0) val id: Int,
    @JvmField @field:Position(1) val properties: Map<String, @JvmSuppressWildcards Variant<*>>,
    @JvmField @field:Position(2) val children: List<@JvmSuppressWildcards Variant<*>>,
) : Struct()

class DBusReply<A, B>(
    @JvmField @field:Position(0) val first: A,
    @JvmField @field:Position(1) val second: B,
) : Tuple()

class MenuItemProperties(
    @JvmField @field:Position(0) val id: Int,
    @JvmField @field:Position(1) val properties: Map<String, @JvmSuppressWildcards Variant<*>>,
) : Struct()

class MenuEvent(
    @JvmField @field:Position(0) val id: Int,
    @JvmField @field:Position(1) val eventId: String,
    @JvmField @field:Position(2) val data: Variant<*>,
    @JvmField @field:Position(3) val timestamp: UInt32,
) : Struct()
