package com.rix.mugenx.feature.player

import com.rix.mugenx.core.common.AppLog
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.LongByReference
import java.awt.Frame
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.Future
import javax.swing.SwingUtilities

/**
 * Windows 10 and 11: the system media transport controls, which are the box over the volume
 * slider and on the lock screen, and the media keys, also while another app is in front. Java has
 * no API for them, so the Windows Runtime is called through JNA. One instance per process.
 *
 * The numbers are the positions of the methods in the interfaces (windows.media.idl of the SDK).
 */
internal class WindowsNowPlaying(private val actions: MediaActions) : SystemNowPlaying {
    private val window = Frame().apply { addNotify() }

    private val thread = Executors.newSingleThreadExecutor { work ->
        Thread(work, "system-media-controls").apply { isDaemon = true }
    }

    private val buttonPressed = WindowsEventHandler(BUTTON_PRESSED_HANDLER) { args ->
        val button = IntByReference()
        args.call(EventArgs.GET_BUTTON, button)
        onButton(button.value)
    }

    private lateinit var controls: Pointer
    private lateinit var updater: Pointer
    private var timeline: Timeline? = null
    private var shown: PlayingVideo? = null

    init {
        val handle = Native.getWindowPointer(window)
        val setUp: Future<*> = thread.submit { setUp(handle) }
        runCatching { setUp.get() }.onFailure {
            thread.shutdown()
            window.dispose()
            throw it
        }
    }

    private fun setUp(window: Pointer) {
        WindowsRuntime.initialize()
        controls = WindowsRuntime.activationFactory(CONTROLS_CLASS, CONTROLS_INTEROP).use { factory ->
            factory.callForObject(GET_FOR_WINDOW, window, WindowsRuntime.guid(CONTROLS))
        }
        updater = controls.callForObject(Controls.GET_DISPLAY_UPDATER)
        controls.call(Controls.PUT_ENABLED, NO)
        controls.call(Controls.PUT_PLAY_ENABLED, YES)
        controls.call(Controls.PUT_PAUSE_ENABLED, YES)
        controls.call(Controls.ADD_BUTTON_PRESSED, buttonPressed.pointer, LongByReference())
        timeline = runCatching { controls.queryInterface(CONTROLS_2)?.let(::Timeline) }
            .onFailure { AppLog.w(TAG, "no progress in the media controls", it) }.getOrNull()
    }

    private fun onButton(button: Int) = SwingUtilities.invokeLater {
        when (button) {
            BUTTON_PLAY -> actions.play()
            BUTTON_PAUSE -> actions.pause()
            BUTTON_NEXT -> actions.next()
            BUTTON_PREVIOUS -> actions.previous()
        }
    }

    override fun show(video: PlayingVideo) = onThread {
        val before = shown
        if (before == null) controls.call(Controls.PUT_ENABLED, YES)
        controls.call(Controls.PUT_PREVIOUS_ENABLED, video.hasPrevious.asBoolean())
        controls.call(Controls.PUT_NEXT_ENABLED, video.hasNext.asBoolean())
        controls.call(Controls.PUT_STATUS, if (video.playing) STATUS_PLAYING else STATUS_PAUSED)
        if (before?.title != video.title) {
            updater.call(Updater.PUT_TYPE, TYPE_VIDEO)
            updater.callForObject(Updater.GET_VIDEO).use { properties ->
                WindowsRuntime.withString(video.title) { properties.call(VideoProperties.PUT_TITLE, it) }
            }
            updater.call(Updater.UPDATE)
        }
        shown = video
        timeline?.show(video.positionMs, video.durationMs)
    }

    override fun clear() = onThread {
        shown = null
        controls.call(Controls.PUT_STATUS, STATUS_CLOSED)
        updater.call(Updater.CLEAR_ALL)
        updater.call(Updater.UPDATE)
        controls.call(Controls.PUT_ENABLED, NO)
    }

    private fun onThread(work: () -> Unit) {
        thread.execute { runCatching(work).onFailure { AppLog.w(TAG, "media controls not updated", it) } }
    }

    private class Timeline(private val controls: Pointer) {
        private val properties = WindowsRuntime.activate(TIMELINE_CLASS).use {
            checkNotNull(it.queryInterface(TIMELINE)) { "no timeline" }
        }

        fun show(positionMs: Long, durationMs: Long) {
            val end = durationMs.coerceAtLeast(0) * TICKS_PER_MS
            properties.call(PUT_START, 0L)
            properties.call(PUT_MIN_SEEK, 0L)
            properties.call(PUT_END, end)
            properties.call(PUT_MAX_SEEK, end)
            properties.call(PUT_POSITION, (positionMs * TICKS_PER_MS).coerceIn(0L, end))
            controls.call(UPDATE_TIMELINE, properties)
        }

        private companion object {
            const val UPDATE_TIMELINE = 12
            const val PUT_START = 7
            const val PUT_END = 9
            const val PUT_MIN_SEEK = 11
            const val PUT_MAX_SEEK = 13
            const val PUT_POSITION = 15

            const val TICKS_PER_MS = 10_000L
        }
    }

    private object Controls {
        const val PUT_STATUS = 7
        const val GET_DISPLAY_UPDATER = 8
        const val PUT_ENABLED = 11
        const val PUT_PLAY_ENABLED = 13
        const val PUT_PAUSE_ENABLED = 17
        const val PUT_PREVIOUS_ENABLED = 25
        const val PUT_NEXT_ENABLED = 27
        const val ADD_BUTTON_PRESSED = 32
    }

    private object Updater {
        const val PUT_TYPE = 7
        const val GET_VIDEO = 13
        const val CLEAR_ALL = 16
        const val UPDATE = 17
    }

    private object VideoProperties {
        const val PUT_TITLE = 7
    }

    internal object EventArgs {
        const val GET_BUTTON = 6
    }

    private companion object {
        const val TAG = "WindowsNowPlaying"
        const val CONTROLS_CLASS = "Windows.Media.SystemMediaTransportControls"
        const val TIMELINE_CLASS = "Windows.Media.SystemMediaTransportControlsTimelineProperties"
        const val GET_FOR_WINDOW = 6

        val CONTROLS_INTEROP: UUID = UUID.fromString("ddb0472d-c911-4a1f-86d9-dc3d71a95f5a")
        val CONTROLS: UUID = UUID.fromString("99fa3ff4-1742-42a6-902e-087d41f965ec")
        val CONTROLS_2: UUID = UUID.fromString("ea98d2f6-7f3c-4af2-a586-72889808efb1")
        val TIMELINE: UUID = UUID.fromString("5125316a-c3a2-475b-8507-93534dc88f15")

        val BUTTON_PRESSED_HANDLER: UUID = UUID.fromString("0557e996-7b23-5bae-aa81-ea0d671143a4")

        const val STATUS_CLOSED = 0
        const val STATUS_PLAYING = 3
        const val STATUS_PAUSED = 4
        const val TYPE_VIDEO = 2
        const val BUTTON_PLAY = 0
        const val BUTTON_PAUSE = 1
        const val BUTTON_NEXT = 6
        const val BUTTON_PREVIOUS = 7

        const val YES: Byte = 1
        const val NO: Byte = 0

        fun Boolean.asBoolean(): Byte = if (this) YES else NO
    }
}
