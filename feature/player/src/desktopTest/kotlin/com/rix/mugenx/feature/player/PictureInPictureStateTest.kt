package com.rix.mugenx.feature.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PictureInPictureStateTest {
    private val state = PictureInPictureState()

    private fun update(
        onCurrentWorkspace: Boolean?,
        playWhenReady: Boolean = true,
        enabled: Boolean = true,
        hasVideo: Boolean = true,
    ) = state.update(enabled, hasVideo, playWhenReady, onCurrentWorkspace)

    @Test
    fun opensWhenAPlayingVideoIsLeftAndClosesOnReturn() {
        assertFalse(update(onCurrentWorkspace = true))
        assertTrue(update(onCurrentWorkspace = false))
        assertFalse(update(onCurrentWorkspace = true))
    }

    @Test
    fun aPausedVideoDoesNotOpenIt() {
        assertFalse(update(onCurrentWorkspace = false, playWhenReady = false))
        assertFalse(update(onCurrentWorkspace = false))
    }

    @Test
    fun pausingFromTheWindowKeepsIt() {
        update(onCurrentWorkspace = false)
        assertTrue(update(onCurrentWorkspace = false, playWhenReady = false))
    }

    @Test
    fun staysClosedOnceDismissed() {
        update(onCurrentWorkspace = false)
        state.dismiss()
        assertFalse(update(onCurrentWorkspace = false))
        update(onCurrentWorkspace = true)
        assertTrue(update(onCurrentWorkspace = false))
    }

    @Test
    fun followsTheSettingAndThePlayback() {
        assertFalse(update(onCurrentWorkspace = false, enabled = false))
        update(onCurrentWorkspace = true)
        update(onCurrentWorkspace = false)
        assertFalse(update(onCurrentWorkspace = false, hasVideo = false))
    }

    @Test
    fun anUnknownWorkspaceChangesNothing() {
        assertFalse(update(onCurrentWorkspace = null))
        update(onCurrentWorkspace = false)
        assertTrue(update(onCurrentWorkspace = null))
    }
}
