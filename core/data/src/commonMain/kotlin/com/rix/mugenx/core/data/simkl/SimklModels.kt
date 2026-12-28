package com.rix.mugenx.core.data.simkl

import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource

/**
 * Simkl domain models (list status, linked user, sign-in code, titles and their list entries) and
 * the JSON they come from. Simkl follows films, series and anime: a [SimklRef] names a title by the
 * ids the app knows, a [SimklItem] is a title of the user's list. Films have no "watching" and
 * "on hold"; scores are whole points out of 10, with 0 for no score.
 */

data class SimklConfig(val clientId: String = "", val appVersion: String = "1.0")

@Serializable
enum class SimklKind(val listKey: String, val activityKey: String, val page: String) {
    MOVIE("movies", "movies", "movies"),
    SHOW("shows", "tv_shows", "tv"),
    ANIME("anime", "anime", "anime"),
}

@Serializable
enum class SimklStatus(val apiName: String, val labelRes: StringResource, val forMovies: Boolean = true) {
    WATCHING("watching", Res.string.mal_status_watching, forMovies = false),
    PLAN_TO_WATCH("plantowatch", Res.string.mal_status_plan_to_watch),
    COMPLETED("completed", Res.string.mal_status_completed),
    ON_HOLD("hold", Res.string.mal_status_on_hold, forMovies = false),
    DROPPED("dropped", Res.string.mal_status_dropped),
    ;

    companion object {
        fun fromApiName(name: String?): SimklStatus? = entries.firstOrNull { it.apiName == name }

        fun of(kind: SimklKind): List<SimklStatus> = entries.filter { kind != SimklKind.MOVIE || it.forMovies }
    }
}

data class SimklUser(val id: Int, val name: String, val avatarUrl: String?)

data class SimklSignInCode(
    val userCode: String,
    val url: String,
    val completeUrl: String,
    internal val deviceCode: String,
    internal val intervalSeconds: Int,
    internal val expiresInSeconds: Int,
)

data class SimklRef(
    val kind: SimklKind,
    val mal: Int? = null,
    val aniList: Int? = null,
    val tmdb: Int? = null,
    val imdb: String? = null,
) {
    companion object {
        fun from(ids: ExternalIds?, type: MediaType): SimklRef? {
            if (ids == null) return null
            if (ids.myAnimeList != null || ids.aniList != null) {
                return SimklRef(SimklKind.ANIME, mal = ids.myAnimeList, aniList = ids.aniList)
            }
            if (type == MediaType.ANIME) return null
            val tmdb = TmdbMatching.parseTmdbRef(ids.tmdb)
            val imdb = TmdbMatching.normalizeImdb(ids.imdb)
            if (tmdb == null && imdb == null) return null
            val movie = tmdb?.kind?.let { it == TmdbKind.MOVIE } ?: (type == MediaType.MOVIE)
            return SimklRef(if (movie) SimklKind.MOVIE else SimklKind.SHOW, tmdb = tmdb?.id, imdb = imdb)
        }
    }
}

@Serializable
data class SimklItem(
    val id: Int,
    val kind: SimklKind,
    val title: String,
    val slug: String? = null,
    val poster: String? = null,
    val status: SimklStatus,
    val progress: Int = 0,
    val episodes: Int? = null,
    val score: Int = 0,
    val nextEpisode: String? = null,
    val lastEpisode: String? = null,
    val mal: Int? = null,
    val aniList: Int? = null,
    val tmdb: Int? = null,
    val imdb: String? = null,
) {
    val coverUrl: String? get() = poster?.let { "https://wsrv.nl/?url=https://simkl.in/posters/${it}_ca.webp&q=90" }

    val url: String get() = "https://simkl.com/${kind.page}/$id/${slug.orEmpty()}"

    val canAdvance: Boolean get() = forward() != null

    val canGoBack: Boolean get() = progress > 0 && backward() != null

    internal fun forward(): SimklEpisode? = when (kind) {
        SimklKind.MOVIE -> null
        SimklKind.SHOW -> SimklEpisode.parse(nextEpisode)
        SimklKind.ANIME -> SimklEpisode.parse(nextEpisode) ?: SimklEpisode(null, progress + 1).takeIf { episodes == null || progress < episodes }
    }

    internal fun backward(): SimklEpisode? = when (kind) {
        SimklKind.MOVIE -> null
        SimklKind.SHOW -> SimklEpisode.parse(lastEpisode)
        SimklKind.ANIME -> SimklEpisode.parse(lastEpisode) ?: SimklEpisode(null, progress).takeIf { progress > 0 }
    }

    internal fun matches(ref: SimklRef): Boolean = kind == ref.kind && (
        ref.mal != null && ref.mal == mal || ref.aniList != null && ref.aniList == aniList ||
            ref.tmdb != null && ref.tmdb == tmdb || ref.imdb != null && ref.imdb == imdb
        )
}

data class SimklMedia(val ref: SimklRef, val entry: SimklItem?)

internal data class SimklEpisode(val season: Int?, val number: Int) {
    companion object {
        private val FORMAT = Regex("""(?:S(\d+))?E(\d+)""", RegexOption.IGNORE_CASE)

        fun parse(text: String?): SimklEpisode? = text?.let(FORMAT::find)?.let {
            SimklEpisode(it.groupValues[1].toIntOrNull(), it.groupValues[2].toInt())
        }
    }
}

@Serializable
internal data class SimklDeviceDto(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val url: String,
    @SerialName("verification_uri_complete") val completeUrl: String? = null,
    @SerialName("expires_in") val expiresIn: Int = 900,
    val interval: Int = 5,
)

@Serializable
internal data class SimklTokenDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
    val scope: String? = null,
)

@Serializable
internal data class SimklErrorDto(val error: String? = null)

@Serializable
internal data class SimklSettingsDto(val user: SimklUserDto = SimklUserDto(), val account: SimklAccountDto)

@Serializable
internal data class SimklUserDto(val name: String? = null, val avatar: String? = null)

@Serializable
internal data class SimklAccountDto(val id: Int)

@Serializable
internal data class SimklIdsDto(
    val simkl: Int? = null,
    @SerialName("simkl_id") val simklId: Int? = null,
    val slug: String? = null,
    val mal: String? = null,
    val anilist: String? = null,
    val tmdb: String? = null,
    val imdb: String? = null,
)

@Serializable
internal data class SimklTitleDto(val title: String? = null, val poster: String? = null, val ids: SimklIdsDto = SimklIdsDto())

@Serializable
internal data class SimklRowDto(
    val status: String? = null,
    @SerialName("user_rating") val rating: Int? = null,
    @SerialName("watched_episodes_count") val watched: Int? = null,
    @SerialName("total_episodes_count") val total: Int? = null,
    @SerialName("next_to_watch") val next: String? = null,
    @SerialName("last_watched") val last: String? = null,
    val movie: SimklTitleDto? = null,
    val show: SimklTitleDto? = null,
) {
    val id: Int? get() = (movie ?: show)?.ids?.let { it.simkl ?: it.simklId }

    fun toItem(kind: SimklKind): SimklItem? {
        val title = movie ?: show ?: return null
        return SimklItem(
            id = id ?: return null,
            kind = kind,
            title = title.title?.ifBlank { null } ?: "Simkl $id",
            slug = title.ids.slug,
            poster = title.poster?.ifBlank { null },
            status = SimklStatus.fromApiName(status) ?: return null,
            progress = watched ?: 0,
            episodes = total?.takeIf { it > 0 },
            score = rating ?: 0,
            nextEpisode = next,
            lastEpisode = last,
            mal = title.ids.mal?.toIntOrNull(),
            aniList = title.ids.anilist?.toIntOrNull(),
            tmdb = title.ids.tmdb?.toIntOrNull(),
            imdb = title.ids.imdb,
        )
    }
}

@Serializable
internal data class SimklRowsDto(
    val movies: List<SimklRowDto>? = null,
    val shows: List<SimklRowDto>? = null,
    val anime: List<SimklRowDto>? = null,
) {
    fun of(kind: SimklKind): List<SimklRowDto> = when (kind) {
        SimklKind.MOVIE -> movies
        SimklKind.SHOW -> shows
        SimklKind.ANIME -> anime
    }.orEmpty()

    val ids: Set<Int> get() = SimklKind.entries.flatMap(::of).mapNotNull { it.id }.toSet()

    fun items(): List<SimklItem> = SimklKind.entries.flatMap { kind -> of(kind).mapNotNull { it.toItem(kind) } }
}
