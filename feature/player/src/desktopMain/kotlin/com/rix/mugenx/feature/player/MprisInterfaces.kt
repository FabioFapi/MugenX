@file:Suppress("FunctionName")

package com.rix.mugenx.feature.player

import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.interfaces.DBusInterface

/*
 * MPRIS, the D-Bus interface of the media players on Linux (specifications.freedesktop.org).
 * Method names are the D-Bus member names, hence the capitals. The properties of both interfaces
 * go through org.freedesktop.DBus.Properties. Times are in microseconds.
 */

@DBusInterfaceName("org.mpris.MediaPlayer2")
interface MprisRoot : DBusInterface {
    fun Raise()
    fun Quit()
}

@DBusInterfaceName("org.mpris.MediaPlayer2.Player")
interface MprisPlayer : DBusInterface {
    fun Next()
    fun Previous()
    fun Pause()
    fun PlayPause()
    fun Stop()
    fun Play()
    fun Seek(offset: Long)
    fun SetPosition(trackId: DBusPath, position: Long)
    fun OpenUri(uri: String)
}
