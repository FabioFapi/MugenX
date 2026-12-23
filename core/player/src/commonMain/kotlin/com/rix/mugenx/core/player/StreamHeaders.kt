package com.rix.mugenx.core.player

import com.rix.mugenx.core.common.hostOf
import kotlin.concurrent.Volatile

/**
 * HTTP headers required by streams (for example Referer), as declared by providers, by host.
 * Media3 has no per-item request headers, so on Android they are added to every request by a
 * ResolvingDataSource; on desktop they are passed to VLC as options and used by the downloader.
 */

class StreamHeaders {

    @Volatile
    private var byHost: Map<String, Map<String, String>> = emptyMap()

    @Volatile
    private var active: Map<String, String> = emptyMap()

    fun setActive(uri: String, headers: Map<String, String>) {
        register(uri, headers)
        active = headers
    }

    fun register(uri: String, headers: Map<String, String>) {
        val host = hostOf(uri) ?: return
        byHost = if (headers.isEmpty()) byHost - host else byHost + (host to headers)
    }

    fun headersFor(uri: String): Map<String, String> = hostOf(uri)?.let { byHost[it] } ?: active
}
