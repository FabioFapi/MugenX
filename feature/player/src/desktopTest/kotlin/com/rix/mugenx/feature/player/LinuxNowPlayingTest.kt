package com.rix.mugenx.feature.player

import com.rix.mugenx.core.common.linux.LinuxSessionBus
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The MPRIS player as other programs see it, through gdbus. Skipped without a session bus or gdbus. */
class LinuxNowPlayingTest {
    private val name = "org.mpris.MediaPlayer2.com.rix.mugenx.test${ProcessHandle.current().pid()}"
    private val actions = RecordedActions()
    private val video = PlayingVideo("Haikyu!! – 1", playing = true, positionMs = 60_000, durationMs = 1_440_000, hasPrevious = false, hasNext = true)
    private val bus = LinuxSessionBus.connection.takeIf { runCatching { run("gdbus", "help") }.isSuccess }
    private val nowPlaying = bus?.let { LinuxNowPlaying(it, actions, name) }

    @AfterTest
    fun close() {
        nowPlaying?.clear()
        bus?.unExportObject("/org/mpris/MediaPlayer2")
    }

    private fun run(vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        check(process.waitFor(5, TimeUnit.SECONDS))
        return output
    }

    private fun call(method: String, vararg args: String) =
        run("gdbus", "call", "--session", "--dest", name, "--object-path", "/org/mpris/MediaPlayer2", "--method", method, *args)

    private fun player(property: String) =
        call("org.freedesktop.DBus.Properties.Get", "org.mpris.MediaPlayer2.Player", property)

    @Test
    fun theVideoIsShown() {
        nowPlaying?.show(video) ?: return
        assertContains(player("PlaybackStatus"), "'Playing'")
        val metadata = player("Metadata")
        assertContains(metadata, "Haikyu!! – 1")
        assertContains(metadata, "'mpris:length': <int64 1440000000>")
        assertContains(metadata, "objectpath '/com/rix/mugenx/video/1'")
        assertContains(call("org.freedesktop.DBus.Properties.GetAll", "org.mpris.MediaPlayer2"), "'Identity': <'MugenX'>")
        nowPlaying.show(video.copy(playing = false))
        assertContains(player("PlaybackStatus"), "'Paused'")
        assertContains(player("Position"), "int64 60000000")
    }

    @Test
    fun commandsReachThePlayer() {
        nowPlaying?.show(video.copy(playing = false)) ?: return
        val player = "org.mpris.MediaPlayer2.Player"
        listOf("Play", "Pause", "PlayPause", "Next", "Previous").forEach { call("$player.$it") }
        assertEquals(listOf("play", "pause", "toggle", "next"), actions.take())
        call("$player.Seek", "10000000")
        call("$player.Seek", "--", "-90000000")
        call("$player.SetPosition", "/com/rix/mugenx/video/1", "300000000")
        call("$player.SetPosition", "/com/rix/mugenx/video/9", "300000000")
        assertEquals(listOf("seek 70", "seek 0", "seek 300"), actions.take())
    }

    @Test
    fun theNameIsHeldOnlyWhileThereIsAVideo() {
        if (nowPlaying == null) return
        fun listed() = name in run("gdbus", "call", "--session", "--dest", "org.freedesktop.DBus", "--object-path", "/", "--method", "org.freedesktop.DBus.ListNames")
        assertFalse(listed())
        nowPlaying.show(video)
        assertEquals(true, listed())
        nowPlaying.clear()
        assertFalse(listed())
    }
}
