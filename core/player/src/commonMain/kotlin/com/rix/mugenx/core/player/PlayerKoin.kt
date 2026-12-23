package com.rix.mugenx.core.player

import com.rix.mugenx.core.data.EpisodeDownloader
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Koin module for the player and downloads. [platformPlayerModule] provides the
 * PlayerEngineFactory, DownloadRepository and CacheRepository of each platform (Media3 on
 * Android, VLC and a plain HTTP downloader on desktop).
 */

val playerModule = module {
    includes(platformPlayerModule)
    singleOf(::StreamHeaders)
    singleOf(::SharedPlayback)
    single { PlayerController(get(), get(), get(), get()) }
    single { WatchedDownloadCleaner(get(), get(), get(), get()) }
    single<EpisodeDownloader> { ProviderEpisodeDownloader(get(), get()) }
    viewModelOf(::AppPlayerViewModel)
}

expect val platformPlayerModule: Module
