package com.rix.mugenx.feature.player

internal data class PlayingVideo(
    val title: String,
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
)

/** The media controls of the system: they show the video, and the media keys reach the app. */
internal interface SystemNowPlaying {
    fun show(video: PlayingVideo)

    fun clear()
}

internal interface MediaActions {
    fun play()
    fun pause()
    fun togglePlayPause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
}
