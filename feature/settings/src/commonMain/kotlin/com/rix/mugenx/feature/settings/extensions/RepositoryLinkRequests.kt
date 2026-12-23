package com.rix.mugenx.feature.settings.extensions

import com.rix.mugenx.core.common.decodeUrlComponent
import com.rix.mugenx.core.common.hostOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pending "add repository" requests coming from mugenx://repo?url=<encoded url> links (the old
 * composestream:// scheme is still accepted).
 * The activity hands the link over, navigation opens the Extensions screen while a request is
 * pending, and the screen asks for confirmation before adding the repository and consuming it.
 * Only http and https manifest URLs are accepted.
 */

class RepositoryLinkRequests {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    fun handle(uri: String?): Boolean {
        if (uri == null || SCHEMES.none { uri.startsWith("$it://$HOST", ignoreCase = true) }) return false
        val query = uri.substringAfter('?', "")
        val url = query.split('&')
            .firstOrNull { it.startsWith("url=") }
            ?.removePrefix("url=")
            ?.let(::decodeUrlComponent)
            ?.trim()
        val scheme = url?.substringBefore("://", "")?.lowercase()
        if (url != null && scheme in setOf("http", "https") && !hostOf(url).isNullOrBlank()) {
            _pending.value = url
        }
        return true
    }

    fun consume() {
        _pending.value = null
    }

    private companion object {
        val SCHEMES = listOf("mugenx", "composestream")
        const val HOST = "repo"
    }
}
