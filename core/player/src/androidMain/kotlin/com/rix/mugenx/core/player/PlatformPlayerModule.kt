package com.rix.mugenx.core.player

import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * Media3 on Android: the two video caches (streaming, downloads) and their data sources, the
 * DownloadManager, the ExoPlayer engine factory and the download service.
 */

object PlayerQualifiers {
    val DOWNLOAD_CACHE = named("downloadCache")
    val STREAM_CACHE = named("streamCache")
    val PLAYBACK_SOURCE = named("playbackDataSource")
    val DOWNLOAD_SOURCE = named("downloadDataSource")
    val HTTP_SOURCE = named("httpDataSource")
}

actual val platformPlayerModule: Module = module {
    single { PlayerCacheModule.databaseProvider(androidContext()) }
    single(PlayerQualifiers.DOWNLOAD_CACHE) { PlayerCacheModule.downloadCache(androidContext(), get()) }
    single(PlayerQualifiers.STREAM_CACHE) { PlayerCacheModule.streamCache(androidContext(), get()) }
    single(PlayerQualifiers.HTTP_SOURCE) { PlayerCacheModule.httpDataSourceFactory(get(), get()) }
    single(PlayerQualifiers.PLAYBACK_SOURCE) {
        PlayerCacheModule.playbackDataSourceFactory(
            downloadCache = get(PlayerQualifiers.DOWNLOAD_CACHE),
            streamCache = get(PlayerQualifiers.STREAM_CACHE),
            http = get(PlayerQualifiers.HTTP_SOURCE),
        )
    }
    single(PlayerQualifiers.DOWNLOAD_SOURCE) {
        PlayerCacheModule.downloadDataSourceFactory(get(PlayerQualifiers.DOWNLOAD_CACHE), get(PlayerQualifiers.HTTP_SOURCE))
    }
    single { PlayerCacheModule.downloadExecutor() }
    single {
        PlayerCacheModule.media3DownloadManager(
            context = androidContext(),
            databaseProvider = get(),
            downloadCache = get(PlayerQualifiers.DOWNLOAD_CACHE),
            downloadDataSourceFactory = get(PlayerQualifiers.DOWNLOAD_SOURCE),
            executor = get(),
            streamHeaders = get(),
        )
    }
    single<PlayerEngineFactory> {
        val context = androidContext()
        val cacheSource = get<androidx.media3.datasource.cache.CacheDataSource.Factory>(PlayerQualifiers.PLAYBACK_SOURCE)
        PlayerEngineFactory { config -> Media3PlayerEngine(context, cacheSource, config) }
    }
    single<VolumeOutput> { SystemVolumeOutput(androidContext()) }
    single<ScreenshotRepository> { MediaStoreScreenshotRepository(androidContext()) }
    single { DownloadNotifications(androidContext()) }
    single { Media3DownloadRepository(androidContext(), get(), get(), get(), get()) } bind DownloadRepository::class
    single<CacheRepository> { Media3CacheRepository(get(PlayerQualifiers.STREAM_CACHE)) }
}
