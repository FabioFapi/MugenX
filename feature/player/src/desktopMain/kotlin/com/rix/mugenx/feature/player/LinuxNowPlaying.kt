package com.rix.mugenx.feature.player

import com.rix.mugenx.core.common.AppLog
import java.io.File
import javax.swing.SwingUtilities
import kotlin.math.abs
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.DBusMemberName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.Variant

/**
 * Linux: the video as an MPRIS player on the session bus. Desktops (GNOME, KDE), shells and bars
 * show it, and send it the media keys, also while another app is in front. The bus name is held
 * only while there is a video.
 */
internal class LinuxNowPlaying(
    private val bus: DBusConnection,
    private val actions: MediaActions,
    private val busName: String = BUS_NAME,
) : SystemNowPlaying {
    @Volatile private var current: Shown? = null
    private var tracks = 0

    private class Shown(val video: PlayingVideo, val trackId: DBusPath, val atNanos: Long) {
        fun positionMs(): Long {
            val elapsed = if (video.playing) (System.nanoTime() - atNanos) / NANOS_PER_MS else 0
            val position = (video.positionMs + elapsed).coerceAtLeast(0)
            return if (video.durationMs > 0) position.coerceAtMost(video.durationMs) else position
        }
    }

    init {
        bus.exportObject(PATH, Player())
    }

    override fun show(video: PlayingVideo) {
        val before = current
        val sameTrack = before != null && before.video.title == video.title
        val trackId = if (sameTrack) before.trackId else DBusPath("$TRACK_PATH${++tracks}")
        val shown = Shown(video, trackId, System.nanoTime())
        val jumped = sameTrack && abs(before.positionMs() - video.positionMs) > JUMP_MS
        current = shown
        if (before == null) {
            runCatching { bus.requestBusName(busName) }.onFailure { AppLog.w(TAG, "MPRIS name not taken", it) }
        }
        val old = before?.let(::playerProperties).orEmpty()
        val changed = playerProperties(shown).filter { (name, value) -> name != POSITION && old[name] != value }
        if (changed.isNotEmpty()) send(Properties.PropertiesChanged(PATH, PLAYER, changed, emptyList()))
        if (jumped) send(PlayerSignals.Seeked(PATH, video.positionMs * MICROS_PER_MS))
    }

    override fun clear() {
        current = null
        runCatching { bus.releaseBusName(busName) }.onFailure { AppLog.w(TAG, "MPRIS name not released", it) }
    }

    private fun send(signal: DBusSignal) {
        runCatching { bus.sendMessage(signal) }.onFailure { AppLog.w(TAG, "MPRIS signal not sent", it) }
    }

    private fun rootProperties(): Map<String, Variant<*>> = mapOf(
        "CanQuit" to Variant(false),
        "CanRaise" to Variant(false),
        "HasTrackList" to Variant(false),
        "Identity" to Variant("MugenX"),
        "DesktopEntry" to Variant(DesktopEntry),
        "SupportedUriSchemes" to Variant(emptyList<String>(), "as"),
        "SupportedMimeTypes" to Variant(emptyList<String>(), "as"),
    )

    private fun playerProperties(shown: Shown?): Map<String, Variant<*>> {
        val video = shown?.video
        val status = when (video?.playing) {
            true -> "Playing"
            false -> "Paused"
            null -> "Stopped"
        }
        return mapOf(
            "PlaybackStatus" to Variant(status),
            "Rate" to Variant(1.0),
            "MinimumRate" to Variant(1.0),
            "MaximumRate" to Variant(1.0),
            "Volume" to Variant(1.0),
            "Metadata" to Variant(shown?.let(::metadata).orEmpty(), "a{sv}"),
            POSITION to Variant((shown?.positionMs() ?: 0) * MICROS_PER_MS),
            "CanGoNext" to Variant(video?.hasNext == true),
            "CanGoPrevious" to Variant(video?.hasPrevious == true),
            "CanPlay" to Variant(video != null),
            "CanPause" to Variant(video != null),
            "CanSeek" to Variant(video != null && video.durationMs > 0),
            "CanControl" to Variant(true),
        )
    }

    private fun metadata(shown: Shown): Map<String, Variant<*>> = buildMap {
        put("mpris:trackid", Variant(shown.trackId))
        put("xesam:title", Variant(shown.video.title))
        if (shown.video.durationMs > 0) put("mpris:length", Variant(shown.video.durationMs * MICROS_PER_MS))
    }

    private inner class Player : MprisRoot, MprisPlayer, Properties {
        override fun getObjectPath(): String = PATH

        override fun Raise() = Unit
        override fun Quit() = Unit
        override fun OpenUri(uri: String) = Unit

        override fun Play() = onPlayer { actions.play() }
        override fun Pause() = onPlayer { actions.pause() }
        override fun PlayPause() = onPlayer { actions.togglePlayPause() }

        override fun Stop() = onPlayer { actions.pause() }
        override fun Next() = onPlayer { if (it.video.hasNext) actions.next() }
        override fun Previous() = onPlayer { if (it.video.hasPrevious) actions.previous() }

        override fun Seek(offset: Long) = onPlayer { seek(it, it.positionMs() + offset / MICROS_PER_MS) }

        override fun SetPosition(trackId: DBusPath, position: Long) = onPlayer {
            val positionMs = position / MICROS_PER_MS
            if (trackId.path == it.trackId.path && positionMs in 0..it.video.durationMs) seek(it, positionMs)
        }

        private fun seek(shown: Shown, positionMs: Long) {
            if (shown.video.durationMs > 0) actions.seekTo(positionMs.coerceIn(0, shown.video.durationMs))
        }

        private fun onPlayer(action: (Shown) -> Unit) = SwingUtilities.invokeLater { current?.let(action) }

        override fun GetAll(interfaceName: String): Map<String, Variant<*>> = when (interfaceName) {
            ROOT -> rootProperties()
            PLAYER -> playerProperties(current)
            else -> emptyMap()
        }

        @Suppress("UNCHECKED_CAST")
        override fun <A : Any?> Get(interfaceName: String, propertyName: String): A =
            GetAll(interfaceName)[propertyName] as A

        override fun <A : Any?> Set(interfaceName: String, propertyName: String, value: A) = Unit
    }

    @DBusInterfaceName(PLAYER)
    internal interface PlayerSignals : DBusInterface {
        @DBusMemberName("Seeked")
        class Seeked(path: String, @JvmField val position: Long) : DBusSignal(path, position)
    }

    private companion object {
        const val TAG = "LinuxNowPlaying"

        const val BUS_NAME = "org.mpris.MediaPlayer2.com.rix.mugenx"
        const val PATH = "/org/mpris/MediaPlayer2"
        const val TRACK_PATH = "/com/rix/mugenx/video/"
        const val ROOT = "org.mpris.MediaPlayer2"
        const val PLAYER = "org.mpris.MediaPlayer2.Player"
        const val POSITION = "Position"
        const val MICROS_PER_MS = 1_000L
        const val NANOS_PER_MS = 1_000_000L

        const val JUMP_MS = 2_500L

        val DesktopEntry = if (File("/.flatpak-info").exists()) "com.rix.mugenx" else "mugenx"
    }
}
