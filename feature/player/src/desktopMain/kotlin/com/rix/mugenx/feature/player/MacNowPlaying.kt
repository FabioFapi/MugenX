package com.rix.mugenx.feature.player

import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import javax.swing.SwingUtilities

/**
 * macOS "Now Playing": the media keys, the headphone buttons and the Control Center control the
 * app, also while another one is in front. Java has no API for it, so MediaPlayer.framework is
 * driven through the Objective-C runtime. One instance per process: it registers a class.
 */
internal class MacNowPlaying(private val actions: MediaActions) : SystemNowPlaying {
    private val objc = NativeLibrary.getInstance("objc")
    private val media = NativeLibrary.getInstance("/System/Library/Frameworks/MediaPlayer.framework/MediaPlayer")
    private val send: Function = objc.getFunction("objc_msgSend")

    private fun interface Command : Callback {
        fun invoke(self: Pointer?, selector: Pointer?, event: Pointer?): NativeLong
    }

    private fun command(action: () -> Unit) = Command { _, _, _ ->
        SwingUtilities.invokeLater(action)
        NativeLong(SUCCESS)
    }

    private val commands: Map<String, Command> = mapOf(
        "playCommand" to command(actions::play),
        "pauseCommand" to command(actions::pause),
        "togglePlayPauseCommand" to command(actions::togglePlayPause),
        "nextTrackCommand" to command(actions::next),
        "previousTrackCommand" to command(actions::previous),
    )

    init {
        val type = objc.getFunction("objc_allocateClassPair")
            .invokePointer(arrayOf<Any?>(objcClass("NSObject"), cString("MugenXMediaCommands"), 0L))
        commands.forEach { (name, callback) ->
            objc.getFunction("class_addMethod").invoke(arrayOf<Any?>(type, selector("$name:"), callback, cString("q@:@")))
        }
        objc.getFunction("objc_registerClassPair").invokeVoid(arrayOf<Any?>(type))
        autoreleased {
            val target = type.call("alloc").call("init")
            commands.keys.forEach { name ->
                commandNamed(name).call("addTarget:action:", target, selector("$name:"))
            }
        }
    }

    override fun show(video: PlayingVideo) = autoreleased {
        val info = objcClass("NSMutableDictionary").call("dictionary")
        fun put(key: String, value: Pointer) {
            val constant = media.getGlobalVariableAddress(key).getPointer(0)
            info.call("setObject:forKey:", value, constant)
        }
        put("MPMediaItemPropertyTitle", objcClass("NSString").call("stringWithUTF8String:", cString(video.title)))
        put("MPMediaItemPropertyPlaybackDuration", number(video.durationMs.coerceAtLeast(0) / 1000.0))
        put("MPNowPlayingInfoPropertyElapsedPlaybackTime", number(video.positionMs.coerceAtLeast(0) / 1000.0))
        put("MPNowPlayingInfoPropertyPlaybackRate", number(if (video.playing) 1.0 else 0.0))
        enable(commands.keys, true)
        enable(listOf("previousTrackCommand"), video.hasPrevious)
        enable(listOf("nextTrackCommand"), video.hasNext)
        val center = objcClass("MPNowPlayingInfoCenter").call("defaultCenter")
        center.call("setNowPlayingInfo:", info)
        center.call("setPlaybackState:", if (video.playing) PLAYING else PAUSED)
    }

    override fun clear() = autoreleased {
        enable(commands.keys, false)
        val center = objcClass("MPNowPlayingInfoCenter").call("defaultCenter")
        center.call("setNowPlayingInfo:", null)
        center.call("setPlaybackState:", STOPPED)
    }

    private fun enable(names: Collection<String>, enabled: Boolean) =
        names.forEach { commandNamed(it).call("setEnabled:", if (enabled) 1.toByte() else 0.toByte()) }

    private fun commandNamed(name: String): Pointer =
        objcClass("MPRemoteCommandCenter").call("sharedCommandCenter").call(name)

    private fun number(value: Double): Pointer = objcClass("NSNumber").call("numberWithDouble:", value)

    private fun objcClass(name: String): Pointer = objc.getFunction("objc_getClass").invokePointer(arrayOf<Any?>(cString(name)))

    private fun selector(name: String): Pointer = objc.getFunction("sel_registerName").invokePointer(arrayOf<Any?>(cString(name)))

    private fun Pointer.call(method: String, vararg args: Any?): Pointer =
        send.invokePointer(arrayOf<Any?>(this, selector(method), *args)) ?: this

    private fun cString(text: String): ByteArray = text.encodeToByteArray() + 0

    private fun autoreleased(block: () -> Unit) {
        val pool = objc.getFunction("objc_autoreleasePoolPush").invokePointer(emptyArray())
        try {
            block()
        } finally {
            objc.getFunction("objc_autoreleasePoolPop").invokeVoid(arrayOf<Any?>(pool))
        }
    }

    private companion object {
        const val SUCCESS = 0L
        const val PLAYING = 1L
        const val PAUSED = 2L
        const val STOPPED = 3L
    }
}
