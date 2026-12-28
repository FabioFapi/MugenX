package com.rix.mugenx.core.data.share

import com.rix.mugenx.core.common.decodeUrlComponent
import com.rix.mugenx.core.common.encodeUrlComponent
import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PersonCredit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The link of a shared title: a web page (docs/open/index.html, on GitHub Pages) that opens
 * mugenx://title with the same data. It carries names, year, type and public ids, never the source
 * it was opened from: whoever receives it finds the title in their own sources. The data follows
 * "#", so browsers do not send it to the site.
 *
 * [SharedTitleRequests] holds the title of an opened link until the app shows it.
 */
object TitleLink {
    private const val PAGE = "https://fabiofapi.github.io/MugenX/open/"
    private const val APP_LINK = "mugenx://title"
    private const val MAX_NAMES = 3
    private const val MAX_NAME_LENGTH = 200

    fun of(item: MediaItem, ids: ExternalIds, otherName: String? = null): String {
        val tmdb = TmdbMatching.parseTmdbRef(ids.tmdb)
        val movie = tmdb?.kind?.let { it == TmdbKind.MOVIE } ?: (item.type == MediaType.MOVIE)
        val names = listOfNotNull(item.title, otherName).map { it.trim().take(MAX_NAME_LENGTH) }.filter { it.isNotEmpty() }.distinct()
        val data = buildList {
            names.forEach { add("t" to it) }
            item.year?.let { add("y" to it.toString()) }
            add("k" to if (movie) "movie" else "tv")
            if (item.type == MediaType.ANIME) add("a" to "1")
            tmdb?.let { add("tmdb" to it.id.toString()) }
            ids.aniList?.let { add("anilist" to it.toString()) }
        }
        return PAGE + "#" + data.joinToString("&") { (name, value) -> "$name=${encode(value)}" }
    }

    fun parse(uri: String?): PersonCredit? {
        if (!isLink(uri)) return null
        val data = uri.orEmpty().substringAfter('?', "").substringBefore('#').split('&').mapNotNull { part ->
            val value = runCatching { decodeUrlComponent(part.substringAfter('=', "")) }.getOrNull()?.trim()
            value?.takeIf { it.isNotEmpty() }?.let { part.substringBefore('=') to it }
        }
        fun number(name: String) = data.firstOrNull { it.first == name }?.second?.toIntOrNull()?.takeIf { it > 0 }
        val names = data.filter { it.first == "t" }.map { it.second.take(MAX_NAME_LENGTH) }.distinct().take(MAX_NAMES)
        if (names.isEmpty()) return null
        val movie = ("k" to "movie") in data
        val anime = ("a" to "1") in data
        return PersonCredit(
            titles = names,
            year = number("y"),
            type = if (anime) MediaType.ANIME else if (movie) MediaType.MOVIE else MediaType.TV_SHOW,
            isMovie = movie,
            isAnimation = anime,
            posterUrl = null,
            score = null,
            roles = emptySet(),
            tmdbId = number("tmdb"),
            aniListId = number("anilist"),
        )
    }

    internal fun isLink(uri: String?): Boolean =
        uri != null && uri.substringBefore('?').trimEnd('/').equals(APP_LINK, ignoreCase = true)

    private fun encode(value: String): String = encodeUrlComponent(value).replace("+", "%20").replace("*", "%2A")
}

class SharedTitleRequests {
    private val _pending = MutableStateFlow<PersonCredit?>(null)
    val pending: StateFlow<PersonCredit?> = _pending.asStateFlow()

    fun handle(uri: String?): Boolean {
        if (!TitleLink.isLink(uri)) return false
        TitleLink.parse(uri)?.let { _pending.value = it }
        return true
    }

    fun consume() {
        _pending.value = null
    }
}
