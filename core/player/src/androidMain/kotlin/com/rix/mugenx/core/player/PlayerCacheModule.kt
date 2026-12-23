package com.rix.mugenx.core.player

import android.content.Context
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.DefaultDownloadIndex
import androidx.media3.exoplayer.offline.DownloadManager
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Android only. Media3 caches and data sources: a size-limited streaming cache and an unlimited
 * download cache, plus the DownloadManager.
 */

private const val STREAM_CACHE_MAX_BYTES = 512L * 1024 * 1024

const val MAX_PARALLEL_DOWNLOADS = 5

object PlayerCacheModule {

    fun databaseProvider(context: Context): DatabaseProvider =
        StandaloneDatabaseProvider(context)

    fun downloadDir(context: Context): File = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads")

    fun downloadCache(context: Context, databaseProvider: DatabaseProvider): Cache =
        SimpleCache(downloadDir(context), NoOpCacheEvictor(), databaseProvider)

    fun streamCache(context: Context, databaseProvider: DatabaseProvider): Cache =
        SimpleCache(File(context.cacheDir, "media"), LeastRecentlyUsedCacheEvictor(STREAM_CACHE_MAX_BYTES), databaseProvider)

    fun httpDataSourceFactory(okHttpClient: OkHttpClient, streamHeaders: StreamHeaders): DataSource.Factory =
        ResolvingDataSource.Factory(OkHttpDataSource.Factory(okHttpClient), streamHeaders.media3Resolver())

    fun playbackDataSourceFactory(downloadCache: Cache, streamCache: Cache, http: DataSource.Factory): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(downloadCache)
            .setCacheWriteDataSinkFactory(null)
            .setUpstreamDataSourceFactory(
                CacheDataSource.Factory()
                    .setCache(streamCache)
                    .setUpstreamDataSourceFactory(http),
            )

    fun downloadDataSourceFactory(downloadCache: Cache, http: DataSource.Factory): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(http)

    fun downloadExecutor(): Executor = Executors.newFixedThreadPool(MAX_PARALLEL_DOWNLOADS)

    fun media3DownloadManager(
        context: Context,
        databaseProvider: DatabaseProvider,
        downloadCache: Cache,
        downloadDataSourceFactory: CacheDataSource.Factory,
        executor: Executor,
        streamHeaders: StreamHeaders,
    ): DownloadManager {
        runCatching {
            DefaultDownloadIndex(databaseProvider).getDownloads().use { cursor ->
                while (cursor.moveToNext()) {
                    val request = cursor.download.request
                    DownloadMetadata.decode(request.data)?.let { streamHeaders.register(request.uri.toString(), it.headers) }
                }
            }
        }
        return DownloadManager(context, databaseProvider, downloadCache, downloadDataSourceFactory, executor).apply {
            resumeDownloads()
        }
    }
}

fun StreamHeaders.media3Resolver(): ResolvingDataSource.Resolver = ResolvingDataSource.Resolver { dataSpec: DataSpec ->
    val extra = headersFor(dataSpec.uri.toString())
    if (extra.isEmpty()) dataSpec else dataSpec.withRequestHeaders(extra + dataSpec.httpRequestHeaders)
}
