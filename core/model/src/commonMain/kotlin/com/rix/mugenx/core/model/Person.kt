package com.rix.mugenx.core.model

import kotlinx.serialization.Serializable

/**
 * People who make films, series and anime (directors, actors, voice actors, writers), the titles
 * they worked on ([PersonCredit]) and the search of one of those titles among the user's sources
 * ([TitleSearch]). A credit is not a playable title: it becomes one only when a source has it.
 */

@Serializable
enum class PersonRole { DIRECTING, CREATING, ACTING, VOICE, WRITING, OTHER }

@Serializable
data class Person(
    val name: String,
    val photoUrl: String? = null,
    val tmdbId: Int? = null,
    val aniListId: Int? = null,
    val role: PersonRole? = null,
) {
    val key: String get() = "${tmdbId ?: "-"}/${aniListId ?: "-"}/$name"
}

data class PersonCredit(
    val titles: List<String>,
    val year: Int?,
    val type: MediaType,
    val isMovie: Boolean,
    val isAnimation: Boolean,
    val posterUrl: String?,
    val score: Double?,
    val roles: Set<PersonRole>,
    val tmdbId: Int? = null,
    val aniListId: Int? = null,
) {
    val title: String get() = titles.first()

    val key: String get() = "$isMovie/${tmdbId ?: "-"}/${aniListId ?: "-"}"
}

data class SourceMatch(val item: MediaItem, val providerName: String)

data class TitleSearch(
    val credit: PersonCredit,
    val matches: List<SourceMatch> = emptyList(),
    val searching: Boolean = true,
    val failedSources: Int = 0,
    val noSources: Boolean = false,
) {
    val onlyMatch: MediaItem? get() = if (searching) null else matches.singleOrNull()?.item
}
