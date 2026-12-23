package com.rix.mugenx.core.player

import androidx.media3.common.Player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.android.ext.android.inject

/**
 * Media session service exposing the app player as a MediaSession: system notification and
 * lock screen controls, headset and media keys, and playback in the background. When the app is
 * closed from the recents the playback stops and the service with it, even while playing.
 */

class PlaybackService : MediaSessionService() {

    private val controller: PlayerController by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val openApp = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val created = MediaSession.Builder(this, controller.player.value.media3())
            .apply { if (openApp != null) setSessionActivity(openApp) }
            .build()
        session = created
        scope.launch {
            controller.player.collect { engine -> val p = engine.media3(); if (created.player !== p) created.player = p }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        session?.player?.pause()
        scope.launch {
            withTimeoutOrNull(SAVE_PROGRESS_TIMEOUT_MS) { runCatching { controller.saveProgress() } }
            controller.stop()
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        session?.release()
        session = null
        super.onDestroy()
    }

    private companion object {
        const val SAVE_PROGRESS_TIMEOUT_MS = 1_500L
    }
}

fun PlayerEngine.media3(): Player = (this as Media3PlayerEngine).media3
