package com.rix.mugenx.core.data.linux

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.linux.LinuxSessionBus
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.swing.SwingUtilities
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.interfaces.DBus
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant

/**
 * Tray icon for Linux desktops whose bar only shows StatusNotifierItem icons (Wayland bars such
 * as Quickshell, Waybar or Hyprpanel, KDE Plasma 6, GNOME with the AppIndicator extension), where
 * java.awt.SystemTray finds no XEmbed tray. The icon is exported on the session bus, registered
 * with the bar's StatusNotifierWatcher (again when the bar restarts), and its menu is a
 * com.canonical.dbusmenu with the open and quit entries. Callbacks run on the AWT event thread,
 * the Compose desktop UI thread.
 */
internal class LinuxStatusNotifier private constructor(
    private val bus: DBusConnection,
    private val busName: String,
) {
    @Volatile private var openLabel = "Open"

    @Volatile private var quitLabel = "Quit"

    @Volatile private var onOpen: () -> Unit = {}

    @Volatile private var onQuit: () -> Unit = {}

    @Volatile private var revision = 1L

    private var item: Item? = null
    private var menu: Menu? = null
    private var watcherHandler: AutoCloseable? = null

    private fun export(image: BufferedImage?) {
        val pixmaps = image?.let { src -> IconSizes.map { pixmapOf(src, it) } }.orEmpty()
        val exportedItem = Item(pixmaps)
        val exportedMenu = Menu()
        bus.exportObject(ITEM_PATH, exportedItem)
        bus.exportObject(MENU_PATH, exportedMenu)
        item = exportedItem
        menu = exportedMenu
        bus.requestBusName(busName)
        watcherHandler = bus.addSigHandler(DBus.NameOwnerChanged::class.java) { signal ->
            if (signal.name == WATCHER && signal.newOwner.isNotEmpty()) registerWithWatcher()
        }
        registerWithWatcher()
    }

    private fun registerWithWatcher() {
        runCatching {
            bus.getRemoteObject(WATCHER, WATCHER_PATH, StatusNotifierWatcher::class.java)
                .RegisterStatusNotifierItem(busName)
        }.onFailure { AppLog.w(TAG, "tray registration failed", it) }
    }

    fun setMenu(openLabel: String, quitLabel: String, onOpen: () -> Unit, onQuit: () -> Unit) {
        val changed = openLabel != this.openLabel || quitLabel != this.quitLabel
        this.openLabel = openLabel
        this.quitLabel = quitLabel
        this.onOpen = onOpen
        this.onQuit = onQuit
        if (!changed) return
        revision++
        runCatching { bus.sendMessage(DBusMenu.LayoutUpdated(MENU_PATH, UInt32(revision), 0)) }
            .onFailure { AppLog.w(TAG, "menu update failed", it) }
    }

    fun remove() {
        runCatching { watcherHandler?.close() }
        runCatching { bus.releaseBusName(busName) }
        runCatching { bus.unExportObject(ITEM_PATH) }
        runCatching { bus.unExportObject(MENU_PATH) }
    }

    private fun onUiThread(action: () -> Unit) = SwingUtilities.invokeLater(action)

    private inner class Item(private val pixmaps: List<IconPixmap>) : StatusNotifierItem, Properties {
        override fun getObjectPath(): String = ITEM_PATH

        override fun Activate(x: Int, y: Int) = onUiThread { onOpen() }

        override fun SecondaryActivate(x: Int, y: Int) = onUiThread { onOpen() }

        override fun ContextMenu(x: Int, y: Int) = Unit

        override fun Scroll(delta: Int, orientation: String) = Unit

        private fun properties(): Map<String, Variant<*>> = mapOf(
            "Category" to Variant("ApplicationStatus"),
            "Id" to Variant(APP_ID),
            "Title" to Variant(APP_NAME),
            "Status" to Variant("Active"),
            "WindowId" to Variant(0),
            "IconName" to Variant(""),
            "IconPixmap" to Variant(pixmaps, "a(iiay)"),
            "OverlayIconName" to Variant(""),
            "AttentionIconName" to Variant(""),
            "ToolTip" to Variant(ToolTip("", emptyList(), APP_NAME, ""), "(sa(iiay)ss)"),
            "ItemIsMenu" to Variant(false),
            "Menu" to Variant(DBusPath(MENU_PATH)),
        )

        @Suppress("UNCHECKED_CAST")
        override fun <A : Any?> Get(interfaceName: String, propertyName: String): A =
            properties()[propertyName]?.value as A

        override fun <A : Any?> Set(interfaceName: String, propertyName: String, value: A) = Unit

        override fun GetAll(interfaceName: String): Map<String, Variant<*>> = properties()
    }

    private inner class Menu : DBusMenu, Properties {
        override fun getObjectPath(): String = MENU_PATH

        private fun itemProperties(id: Int): Map<String, Variant<*>> = when (id) {
            ROOT_ID -> mapOf("children-display" to Variant("submenu"))
            OPEN_ID -> mapOf("label" to Variant(openLabel), "enabled" to Variant(true), "visible" to Variant(true))
            SEPARATOR_ID -> mapOf("type" to Variant("separator"), "visible" to Variant(true))
            QUIT_ID -> mapOf("label" to Variant(quitLabel), "enabled" to Variant(true), "visible" to Variant(true))
            else -> emptyMap()
        }

        private fun layout(id: Int, depth: Int): MenuLayout {
            val children = if (id == ROOT_ID && depth != 0) {
                listOf(OPEN_ID, SEPARATOR_ID, QUIT_ID).map { Variant(layout(it, depth - 1), LAYOUT_SIGNATURE) }
            } else {
                emptyList()
            }
            return MenuLayout(id, itemProperties(id), children)
        }

        override fun GetLayout(parentId: Int, recursionDepth: Int, propertyNames: List<String>): DBusReply<UInt32, MenuLayout> =
            DBusReply(UInt32(revision), layout(parentId, recursionDepth))

        override fun GetGroupProperties(ids: List<Int>, propertyNames: List<String>): List<MenuItemProperties> =
            ids.map { MenuItemProperties(it, itemProperties(it)) }

        override fun GetProperty(id: Int, name: String): Variant<*> = itemProperties(id)[name] ?: Variant("")

        override fun Event(id: Int, eventId: String, data: Variant<*>, timestamp: UInt32) {
            if (eventId != "clicked") return
            when (id) {
                OPEN_ID -> onUiThread { onOpen() }
                QUIT_ID -> onUiThread { onQuit() }
            }
        }

        override fun EventGroup(events: List<MenuEvent>): List<Int> {
            events.forEach { Event(it.id, it.eventId, it.data, it.timestamp) }
            return emptyList()
        }

        override fun AboutToShow(id: Int): Boolean = false

        override fun AboutToShowGroup(ids: List<Int>): DBusReply<List<Int>, List<Int>> = DBusReply(emptyList(), emptyList())

        private fun properties(): Map<String, Variant<*>> = mapOf(
            "Version" to Variant(UInt32(3)),
            "TextDirection" to Variant("ltr"),
            "Status" to Variant("normal"),
            "IconThemePath" to Variant(emptyList<String>(), "as"),
        )

        @Suppress("UNCHECKED_CAST")
        override fun <A : Any?> Get(interfaceName: String, propertyName: String): A =
            properties()[propertyName]?.value as A

        override fun <A : Any?> Set(interfaceName: String, propertyName: String, value: A) = Unit

        override fun GetAll(interfaceName: String): Map<String, Variant<*>> = properties()
    }

    class ToolTip(
        @JvmField @field:Position(0) val iconName: String,
        @JvmField @field:Position(1) val iconPixmaps: List<IconPixmap>,
        @JvmField @field:Position(2) val title: String,
        @JvmField @field:Position(3) val description: String,
    ) : Struct()

    companion object {
        private const val TAG = "LinuxStatusNotifier"
        private const val APP_ID = "mugenx"
        private const val APP_NAME = "MugenX"
        private const val WATCHER = "org.kde.StatusNotifierWatcher"
        private const val WATCHER_PATH = "/StatusNotifierWatcher"
        private const val ITEM_PATH = "/StatusNotifierItem"
        private const val MENU_PATH = "/MenuBar"
        private const val LAYOUT_SIGNATURE = "(ia{sv}av)"
        private const val ROOT_ID = 0
        private const val OPEN_ID = 1
        private const val SEPARATOR_ID = 2
        private const val QUIT_ID = 3
        private val IconSizes = listOf(22, 32, 48, 64)

        fun start(image: BufferedImage?): LinuxStatusNotifier? {
            val bus = LinuxSessionBus.connection ?: return null
            if (!LinuxSessionBus.hasOwner(WATCHER)) return null
            return runCatching {
                LinuxStatusNotifier(bus, "org.kde.StatusNotifierItem-${ProcessHandle.current().pid()}-1")
                    .also { it.export(image) }
            }.onFailure { AppLog.w(TAG, "StatusNotifierItem export failed", it) }.getOrNull()
        }

        private fun pixmapOf(src: BufferedImage, size: Int): IconPixmap {
            val scaled = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
            scaled.createGraphics().run {
                setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
                drawImage(src, 0, 0, size, size, null)
                dispose()
            }
            val bytes = ByteArray(size * size * 4)
            var i = 0
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val argb = scaled.getRGB(x, y)
                    bytes[i++] = (argb ushr 24).toByte()
                    bytes[i++] = (argb ushr 16).toByte()
                    bytes[i++] = (argb ushr 8).toByte()
                    bytes[i++] = argb.toByte()
                }
            }
            return IconPixmap(size, size, bytes)
        }
    }
}

internal object LinuxNotifications {
    private const val SERVICE = "org.freedesktop.Notifications"

    fun notify(title: String, body: String): Boolean {
        val bus = LinuxSessionBus.connection ?: return false
        return runCatching {
            bus.getRemoteObject(SERVICE, "/org/freedesktop/Notifications", Notifications::class.java)
                .Notify("MugenX", UInt32(0), "", title, body, emptyList(), emptyMap(), -1)
            true
        }.onFailure { AppLog.w("LinuxNotifications", "notification failed", it) }.getOrDefault(false)
    }
}
