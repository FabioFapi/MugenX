package com.rix.mugenx.core.ui.image

import coil3.EventListener
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.CacheStrategy
import coil3.network.HttpException
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.Options
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Call
import okio.IOException
import okio.Path

/**
 * The app's single Coil [ImageLoader], identical on Android and desktop.
 *
 * - Disk cache in its own folder of the app cache ([cacheDir]) with a fixed size, instead of
 *   Coil's default (a share of the disk on Android, the system temp folder on desktop).
 * - Only images reach the disk cache: an HTML/JSON/text answer with code 200 (Cloudflare page,
 *   rate limit, hotlink protection) is never saved, and one saved by an older version is
 *   ignored and downloaded again ([ImagesOnlyCacheStrategy]).
 * - A cached file that cannot be decoded (truncated or corrupt) is removed when its request
 *   fails, so the next attempt downloads it again instead of failing forever ([SelfHealingListener]).
 */
fun newAppImageLoader(
    context: PlatformContext,
    cacheDir: Path,
    callFactory: () -> Call.Factory,
    diskCacheMaxBytes: Long,
): ImageLoader {
    val diskCache = lazy {
        DiskCache.Builder()
            .directory(cacheDir)
            .maxSizeBytes(diskCacheMaxBytes)
            .build()
    }
    return ImageLoader.Builder(context)
        .memoryCache { MemoryCache.Builder().maxSizePercent(context).build() }
        .diskCache { diskCache.value }
        .components {
            @OptIn(ExperimentalCoilApi::class)
            add(OkHttpNetworkFetcherFactory(callFactory = callFactory, cacheStrategy = { ImagesOnlyCacheStrategy }))
        }
        .eventListener(SelfHealingListener { key -> if (diskCache.isInitialized()) diskCache.value.remove(key) })
        .build()
}

const val IMAGE_CACHE_DIR = "images"

@OptIn(ExperimentalCoilApi::class)
private object ImagesOnlyCacheStrategy : CacheStrategy {
    override suspend fun read(
        cacheResponse: NetworkResponse,
        networkRequest: NetworkRequest,
        options: Options,
    ): CacheStrategy.ReadResult =
        if (cacheResponse.isImage()) CacheStrategy.ReadResult(cacheResponse) else CacheStrategy.ReadResult(networkRequest)

    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ): CacheStrategy.WriteResult =
        if (networkResponse.isImage()) CacheStrategy.WriteResult(networkResponse) else CacheStrategy.WriteResult.DISABLED

    private fun NetworkResponse.isImage(): Boolean {
        val type = headers["Content-Type"]?.substringBefore(';')?.trim()?.lowercase()
        return type.isNullOrEmpty() || type.startsWith("image/") || type == "application/octet-stream" || type == "binary/octet-stream"
    }
}

private class SelfHealingListener(private val removeFromDiskCache: (String) -> Unit) : EventListener() {
    override fun onError(request: ImageRequest, result: ErrorResult) {
        val error = result.throwable
        if (error is IOException || error is HttpException) return
        val key = request.diskCacheKey
            ?: (request.data as? String)
            ?: (request.data as? Uri)?.toString()
            ?: return
        scope.launch { runCatching { removeFromDiskCache(key) } }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
