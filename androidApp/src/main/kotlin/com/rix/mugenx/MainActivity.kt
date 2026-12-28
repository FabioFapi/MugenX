package com.rix.mugenx

import com.rix.mugenx.core.data.open.AppOpenRequests
import com.rix.mugenx.core.data.share.SharedTitleRequests
import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Rational
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.DeviceInfo
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.rix.mugenx.core.data.anilist.AniListRepository
import com.rix.mugenx.core.data.myanimelist.MyAnimeListRepository
import com.rix.mugenx.core.data.update.UpdateManager
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.player.PlaybackService
import com.rix.mugenx.core.player.PlayerController
import com.rix.mugenx.core.player.media3
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.device.isTelevision
import com.rix.mugenx.feature.settings.account.TvLinkRequests
import com.rix.mugenx.feature.settings.extensions.RepositoryLinkRequests
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Single activity of the Android app. Enables edge-to-edge and shows the shared
 * MugenXRoot (theme, navigation, player); binds to the PlaybackService, enters Picture-in-Picture when leaving the app during full-screen
 * playback, pauses on leaving the app when background playback is off, completes the AniList and MyAnimeList login redirects and hands mugenx://repo links over to the
 * Extensions screen, and what the widgets ask to open. Shows the splash screen while starting and checks silently for an in-app
 * update, shown in the settings. Its theme is an AppCompat one because the Cast dialogs take their
 * colors from it and crash without them.
 */

class MainActivity : FragmentActivity() {
    private val playerController: PlayerController by inject()
    private val settings: SettingsRepository by inject()
    private val aniList: AniListRepository by inject()
    private val myAnimeList: MyAnimeListRepository by inject()
    private val updateManager: UpdateManager by inject()
    private val repositoryLinks: RepositoryLinkRequests by inject()
    private val sharedTitles: SharedTitleRequests by inject()
    private val openRequests: AppOpenRequests by inject()
    private val tvLinks: TvLinkRequests by inject()
    private var mediaController: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val isTv = isTelevision()
        setContent {
            MugenXRoot(
                onExit = ::finish,
                isTv = isTv,
            )
        }
        handleAniListRedirect(intent)
        if (savedInstanceState == null) updateManager.checkAtStartup()
        if (savedInstanceState == null) handleAppLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAniListRedirect(intent)
        handleAppLink(intent)
    }

    private fun handleAppLink(intent: Intent?) {
        val link = intent?.data?.toString()
        if (!repositoryLinks.handle(link) && !tvLinks.handle(link) && !sharedTitles.handle(link) && !openRequests.handle(link)) return
        setIntent(Intent(intent).setData(null))
    }

    private fun handleAniListRedirect(intent: Intent?) {
        val uri = intent?.data?.toString() ?: return
        when {
            aniList.isRedirect(uri) -> lifecycleScope.launch { aniList.handleRedirect(uri) }
            myAnimeList.isRedirect(uri) -> lifecycleScope.launch { myAnimeList.handleRedirect(uri) }
            else -> return
        }
        setIntent(Intent(intent).setData(null))
    }

    override fun onStart() {
        super.onStart()
        mediaController = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java)))
            .buildAsync()
    }

    override fun onStop() {
        mediaController?.let { MediaController.releaseFuture(it) }
        mediaController = null
        pauseIfNoBackgroundPlayback()
        super.onStop()
    }

    private fun pauseIfNoBackgroundPlayback() {
        if (isChangingConfigurations || settings.preferences.value.backgroundPlayback) return
        val engine = playerController.player.value
        if (!engine.playWhenReady.value) return
        val remote = runCatching { engine.media3().deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE }.getOrDefault(false)
        if (!remote) engine.pause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val player = playerController.player.value
        val shouldPip = settings.preferences.value.pictureInPicture &&
            playerController.isExpanded.value &&
            player.isPlaying.value &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        if (!shouldPip) return
        val size = player.videoSize.value
        val ratio = if (size != null && size.first > 0 && size.second > 0) {
            Rational(size.first, size.second).coerceIn(Rational(100, 239), Rational(239, 100))
        } else {
            Rational(16, 9)
        }
        runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build()) }
    }
}

private fun Rational.coerceIn(min: Rational, max: Rational): Rational = when {
    this < min -> min
    this > max -> max
    else -> this
}
