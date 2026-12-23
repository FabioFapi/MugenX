package com.rix.mugenx.feature.player

import java.util.concurrent.CopyOnWriteArrayList
import javax.swing.SwingUtilities

/** Remembers what the system's media controls asked for. */
internal class RecordedActions : MediaActions {
    private val calls = CopyOnWriteArrayList<String>()

    override fun play() = add("play")
    override fun pause() = add("pause")
    override fun togglePlayPause() = add("toggle")
    override fun next() = add("next")
    override fun previous() = add("previous")
    override fun seekTo(positionMs: Long) = add("seek ${positionMs / 1000}")

    private fun add(call: String) {
        calls += if (SwingUtilities.isEventDispatchThread()) call else "$call off the UI thread"
    }

    fun take(): List<String> {
        SwingUtilities.invokeAndWait {}
        return calls.toList().also { calls.clear() }
    }
}
