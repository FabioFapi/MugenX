package com.rix.mugenx.core.player

import androidx.media3.datasource.cache.Cache

/**
 * Size and clearing of the streaming cache (downloads live in a separate cache).
 */

class Media3CacheRepository(
    private val streamCache: Cache,
) : CacheRepository {
    override fun sizeBytes(): Long = streamCache.cacheSpace

    override fun clear() {
        streamCache.keys.toList().forEach { key -> streamCache.removeResource(key) }
    }
}
