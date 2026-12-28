package com.rix.mugenx.core.player

import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

actual val platformPlayerModule: Module = module {
    single { DesktopDownloadRepository(get(), get(), get(), get()) } bind DownloadRepository::class
    single<CacheRepository> { NoStreamCacheRepository() }
    single { HlsProxy(get()) }
    single<PlayerEngineFactory> {
        val downloads: DesktopDownloadRepository = get()
        val proxy: HlsProxy = get()
        PlayerEngineFactory { config ->
            MpvPlayerEngine.create(downloads::localFileFor, proxy, config)
                ?: VlcPlayerEngine.create(downloads::localFileFor, proxy)
        }
    }
    single<VolumeOutput> { AppVolumeOutput }
    single<ScreenshotRepository> { PicturesFolderScreenshotRepository() }
}
