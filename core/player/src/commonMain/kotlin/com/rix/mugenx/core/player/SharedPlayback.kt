package com.rix.mugenx.core.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Watch-party state the player needs to know about.
 *
 * [following] is set while this device follows someone else's playback (a watch-party guest).
 * Playback must then move only when the host moves it, so AppPlayerViewModel turns off what would
 * move it on its own: the AniSkip automatic skip and the autoplay of the next episode.
 *
 * [inRoom] is set while this device is in a watch-party room (host or guest): the player then
 * hides its buffering indicator, since the sync's own short waits would otherwise flash it.
 */
class SharedPlayback {
    private val _following = MutableStateFlow(false)
    val following: StateFlow<Boolean> = _following.asStateFlow()

    private val _inRoom = MutableStateFlow(false)
    val inRoom: StateFlow<Boolean> = _inRoom.asStateFlow()

    fun setFollowing(following: Boolean) {
        _following.value = following
    }

    fun setInRoom(inRoom: Boolean) {
        _inRoom.value = inRoom
    }
}
