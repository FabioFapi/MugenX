package com.rix.mugenx

import com.rix.mugenx.core.player.WatchedDownloadCleaner
import android.app.Application
import android.content.pm.ApplicationInfo
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.rix.mugenx.core.data.PluginUpdateScheduler
import com.rix.mugenx.core.ui.image.IMAGE_CACHE_DIR
import com.rix.mugenx.core.ui.image.newAppImageLoader
import com.rix.mugenx.core.data.TitleUpdateScheduler
import com.rix.mugenx.core.sync.GoogleDriveConfig
import com.rix.mugenx.core.sync.SyncConfig
import com.rix.mugenx.core.data.myanimelist.MyAnimeListConfig
import com.rix.mugenx.core.data.simkl.SimklConfig
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.sync.SyncManager
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import com.rix.mugenx.feature.widgets.WidgetUpdates
import com.rix.mugenx.feature.widgets.widgetsFeatureModule
import java.io.File
import kotlin.concurrent.thread
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

/**
 * Application class: starts Koin with every module of the app (shared appModules plus the Android
 * context) and gives Coil an ImageLoader backed by the app's OkHttp client, so images use the
 * same DNS settings as every other request. The in-app update configuration comes from BuildConfig
 * (UPDATE_URL, version, debug flag). Also starts the automatic plugin update and new-episode check
 * schedules, and what keeps the home screen widgets up to date.
 */

class MugenXApp : Application(), SingletonImageLoader.Factory {

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        thread(name = "legacy-image-cache-cleanup", isDaemon = true) { File(cacheDir, "image_cache").deleteRecursively() }
        return newAppImageLoader(
            context = context,
            cacheDir = File(cacheDir, IMAGE_CACHE_DIR).toOkioPath(),
            callFactory = { get<OkHttpClient>() },
            diskCacheMaxBytes = 256L * 1024 * 1024,
        )
    }

    override fun onCreate() {
        super.onCreate()
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val updateConfig = UpdateConfig(
            baseUrl = BuildConfig.UPDATE_URL,
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME,
            isDebugBuild = BuildConfig.DEBUG,
        )
        startKoin {
            androidLogger(if (debuggable) Level.INFO else Level.ERROR)
            androidContext(this@MugenXApp)
            modules(
                appModules(
                    updateConfig,
                    WatchPartyConfig(BuildConfig.ROOMS_URL),
                    SyncConfig(
                        BuildConfig.SUPABASE_URL,
                        BuildConfig.SUPABASE_KEY,
                        GoogleDriveConfig(BuildConfig.GOOGLE_CLIENT_ID, BuildConfig.GOOGLE_CLIENT_SECRET),
                    ),
                    TmdbConfig(BuildConfig.TMDB_API_KEY),
                    MyAnimeListConfig(BuildConfig.MAL_CLIENT_ID),
                    SimklConfig(BuildConfig.SIMKL_CLIENT_ID, BuildConfig.VERSION_NAME),
                ) + widgetsFeatureModule,
            )
        }
        get<PluginUpdateScheduler>().start()
        get<TitleUpdateScheduler>().start()
        get<WatchedDownloadCleaner>().start()
        get<SyncManager>().start()
        get<WidgetUpdates>().start()
    }
}
