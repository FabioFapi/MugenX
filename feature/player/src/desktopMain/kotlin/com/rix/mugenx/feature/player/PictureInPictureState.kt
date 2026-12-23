package com.rix.mugenx.feature.player

/**
 * When the desktop picture-in-picture window shows: it opens if the video was playing when the
 * user left the workspace of the app, and stays (also once paused from it) until they come back,
 * close it, or the playback ends. A video paused before leaving does not open it.
 */
class PictureInPictureState {
    private var onAppWorkspace = true
    private var visible = false

    fun update(enabled: Boolean, hasVideo: Boolean, playWhenReady: Boolean, onCurrentWorkspace: Boolean?): Boolean {
        if (onCurrentWorkspace != null) {
            val left = onAppWorkspace && !onCurrentWorkspace
            onAppWorkspace = onCurrentWorkspace
            if (left) visible = playWhenReady
            if (onCurrentWorkspace) visible = false
        }
        if (!enabled || !hasVideo) visible = false
        return visible
    }

    fun dismiss() {
        visible = false
    }
}
