package com.rix.mugenx.core.data.tmdb

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.database.TmdbResponseDao
import com.rix.mugenx.core.database.TmdbResponseEntity
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import okio.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * TMDB endpoints. TMDB is the source of the metadata of every title (covers, descriptions,
 * genres, cast, seasons and episodes: see TitleMetadataRepository), of the ratings and reviews
 * of films and series, and of the calendar of sources that publish none. It never adds titles:
 * which titles exist is decided by the user's providers.
 *
 * Answers are saved for a day, and stand in for longer when TMDB cannot be reached. Only the fields
 * declared here are saved: the rest (the crew of every episode above all) is most of an answer. So
 * a field added here is missing from the answers saved before, until they are asked again, and two
 * calls that read different fields of the same address need a name each to be saved under.
 */

data class TmdbConfig(val apiKey: String = "")

enum class TmdbKind(val path: String) { MOVIE("movie"), TV("tv") }

class TmdbNotFoundException : IOException("TMDB: titolo non trovato")

private class TmdbRefusedException(message: String) : IOException(message)

private class TmdbUnavailableException(message: String, val retryAfter: Duration?) : IOException(message)

class TmdbApi(
    private val client: HttpClient,
    private val json: Json,
    private val config: TmdbConfig,
    private val saved: TmdbResponseDao? = null,
    private val now: () -> Long = ::currentTimeMillis,
) {
    val enabled: Boolean get() = config.apiKey.isNotBlank()

    private val pacer = RequestPacer(REQUEST_SPACING)

    private class Fetch(val text: Deferred<String>, val troubled: Deferred<Unit>)

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lock = Mutex()
    private val inFlight = HashMap<String, Fetch>()
    private var saves = 0

    suspend fun details(kind: TmdbKind, id: Int, language: String): TmdbTitleDto =
        get("${kind.path}/$id", "language" to language)

    suspend fun fullDetails(kind: TmdbKind, id: Int, language: String): TmdbTitleDto {
        val extra = if (kind == TmdbKind.MOVIE) "release_dates" else "content_ratings,aggregate_credits"
        val lang = language.substringBefore('-')
        return get(
            "${kind.path}/$id",
            "language" to language,
            "append_to_response" to "credits,videos,external_ids,images,$extra",
            "include_video_language" to "$lang,en",
            "include_image_language" to "$lang,en,ja,null",
        )
    }

    suspend fun reviews(kind: TmdbKind, id: Int, language: String? = null): TmdbReviewPageDto =
        get("${kind.path}/$id/reviews", *listOfNotNull(language?.let { "language" to it }).toTypedArray())

    suspend fun search(kind: TmdbKind, query: String, language: String): List<TmdbTitleDto> =
        get<TmdbSearchDto>("search/${kind.path}", "query" to query, "language" to language).results

    suspend fun searchPeople(query: String, language: String): List<TmdbPersonDto> =
        get<TmdbPeopleDto>("search/person", "query" to query, "language" to language).results

    suspend fun personCredits(id: Int, language: String): TmdbPersonCreditsDto =
        get("person/$id/combined_credits", "language" to language)

    suspend fun alternativeTitles(kind: TmdbKind, id: Int, region: String? = null): List<String> =
        get<TmdbAlternativeTitlesDto>("${kind.path}/$id/alternative_titles").names(region)

    suspend fun episodeGroups(id: Int): List<TmdbEpisodeGroupSummaryDto> =
        get<TmdbEpisodeGroupsDto>("tv/$id/episode_groups").results

    suspend fun episodeGroup(groupId: String, language: String): List<TmdbEpisodeGroupDto> =
        get<TmdbEpisodeGroupDetailsDto>("tv/episode_group/$groupId", "language" to language).groups

    suspend fun tvAiring(id: Int, language: String): TmdbTvAiringDto =
        load("tv/$id", arrayOf("language" to language), serializer(), savedAs = "airing/")

    suspend fun season(id: Int, seasonNumber: Int, language: String): TmdbSeasonDto =
        get("tv/$id/season/$seasonNumber", "language" to language)

    suspend fun findByImdb(imdbId: String): TmdbFindDto =
        get("find/$imdbId", "external_source" to "imdb_id")

    private suspend inline fun <reified T> get(path: String, vararg params: Pair<String, String>): T =
        load(path, params, serializer<T>())

    private suspend fun <T> load(path: String, params: Array<out Pair<String, String>>, serializer: KSerializer<T>, savedAs: String = ""): T =
        withContext(ioDispatcher) {
            val key = savedAs + path + params.joinToString("&", prefix = "?") { (name, value) -> "$name=$value" }
            val old = savedAnswer(key, serializer)
            if (old != null && now() - old.savedAt in 0 until FRESH_MS) return@withContext old.valueOrThrow()
            val fetch = fetch(key, path, params, serializer)
            if (old == null) return@withContext json.decodeFromString(serializer, fetch.text.await())
            val new = try {
                withTimeoutOrNull(MAX_WAIT_WITH_OLD) {
                    select<String?> {
                        fetch.text.onAwait { it }
                        fetch.troubled.onAwait { null }
                    }?.let { json.decodeFromString(serializer, it) }
                }
            } catch (e: TmdbNotFoundException) {
                throw e
            } catch (_: IOException) {
                null
            } catch (_: SerializationException) {
                null
            }
            new ?: old.valueOrThrow()
        }

    private suspend fun <T> fetch(key: String, path: String, params: Array<out Pair<String, String>>, serializer: KSerializer<T>): Fetch =
        lock.withLock {
            inFlight.getOrPut(key) {
                val troubled = CompletableDeferred<Unit>()
                val text = scope.async {
                    try {
                        val answer = requestWithRetries(path, params) { troubled.complete(Unit) }
                        val text = json.encodeToString(serializer, json.decodeFromString(serializer, answer))
                        save(key, text)
                        text
                    } catch (e: TmdbNotFoundException) {
                        save(key, null)
                        throw e
                    } finally {
                        lock.withLock { inFlight.remove(key) }
                    }
                }
                Fetch(text, troubled)
            }
        }

    private class Saved<T>(val value: T?, val savedAt: Long) {
        fun valueOrThrow(): T = value ?: throw TmdbNotFoundException()
    }

    private suspend fun <T> savedAnswer(key: String, serializer: KSerializer<T>): Saved<T>? = quietly {
        saved?.get(key)?.let { row -> Saved(row.body?.let { json.decodeFromString(serializer, it) }, row.savedAtEpochMillis) }
    }

    private suspend fun save(key: String, body: String?) {
        val dao = saved ?: return
        val clean = lock.withLock { saves++ % SAVES_PER_CLEANING == 0 }
        quietly {
            dao.upsert(TmdbResponseEntity(key, body, body?.length ?: 0, now()))
            if (clean) {
                dao.deleteSavedBefore(now() - KEEP_MS)
                dao.trimToSize(MAX_SAVED_SIZE)
            }
        }
    }

    private inline fun <T> quietly(block: () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Saved TMDB answers not available", e)
            null
        }

    private suspend fun requestWithRetries(path: String, params: Array<out Pair<String, String>>, onFailure: () -> Unit): String {
        repeat(MAX_RETRIES) { attempt ->
            try {
                return requestText(path, params)
            } catch (e: TmdbNotFoundException) {
                throw e
            } catch (e: TmdbRefusedException) {
                throw e
            } catch (e: IOException) {
                onFailure()
                val asked = (e as? TmdbUnavailableException)?.retryAfter
                if (asked != null && asked > MAX_RETRY_AFTER) throw e
                if (asked != null) pacer.pause(asked)
                delay(asked ?: (FIRST_RETRY_DELAY * (1 shl attempt)))
            }
        }
        return requestText(path, params)
    }

    private suspend fun requestText(path: String, params: Array<out Pair<String, String>>): String {
        pacer.awaitTurn()
        val response = client.get("$BASE_URL/$path") {
            parameter("api_key", config.apiKey)
            params.forEach { (key, value) -> parameter(key, value) }
        }
        val code = response.status.value
        val message = "TMDB: HTTP $code su $path"
        return when {
            code in 200..299 -> response.bodyAsText()
            code == 404 -> throw TmdbNotFoundException()
            code == 429 || code >= 500 ->
                throw TmdbUnavailableException(message, response.headers[HttpHeaders.RetryAfter]?.trim()?.toIntOrNull()?.seconds)
            else -> throw TmdbRefusedException(message)
        }
    }

    private companion object {
        const val BASE_URL = "https://api.themoviedb.org/3"

        val REQUEST_SPACING = 33.milliseconds
        const val MAX_RETRIES = 2
        val FIRST_RETRY_DELAY = 500.milliseconds
        val MAX_RETRY_AFTER = 10.seconds

        const val TAG = "TmdbApi"
        const val FRESH_MS = 24L * 60 * 60 * 1000
        val MAX_WAIT_WITH_OLD = 3.seconds
        const val KEEP_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_SAVED_SIZE = 50L * 1024 * 1024
        const val SAVES_PER_CLEANING = 50
    }
}

@Serializable
private data class TmdbEpisodeGroupsDto(val results: List<TmdbEpisodeGroupSummaryDto> = emptyList())

@Serializable
data class TmdbEpisodeGroupSummaryDto(
    val id: String,
    val type: Int = 0,
    @SerialName("episode_count") val episodeCount: Int = 0,
)

@Serializable
private data class TmdbEpisodeGroupDetailsDto(val groups: List<TmdbEpisodeGroupDto> = emptyList())

@Serializable
data class TmdbEpisodeGroupDto(val order: Int = 0, val episodes: List<TmdbEpisodeDto> = emptyList())

@Serializable
private data class TmdbAlternativeTitlesDto(
    val results: List<TmdbAlternativeTitleDto> = emptyList(),
    val titles: List<TmdbAlternativeTitleDto> = emptyList(),
) {
    fun names(region: String?): List<String> =
        (results + titles).filter { region == null || it.region.equals(region, ignoreCase = true) }.map { it.title }
}

@Serializable
private data class TmdbAlternativeTitleDto(val title: String, @SerialName("iso_3166_1") val region: String? = null)

@Serializable
data class TmdbTitleDto(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("genre_ids") val genreIds: List<Int> = emptyList(),
    val genres: List<TmdbGenreDto> = emptyList(),
    @SerialName("vote_average") val voteAverage: Double? = null,
    @SerialName("vote_count") val voteCount: Int = 0,
    val popularity: Double = 0.0,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    val tagline: String? = null,
    val status: String? = null,
    val runtime: Int? = null,
    @SerialName("episode_run_time") val episodeRunTime: List<Int> = emptyList(),
    val seasons: List<TmdbSeasonSummaryDto> = emptyList(),
    val credits: TmdbCreditsDto? = null,
    @SerialName("created_by") val createdBy: List<TmdbCrewDto> = emptyList(),
    @SerialName("aggregate_credits") val aggregateCredits: TmdbAggregateCreditsDto? = null,
    val videos: TmdbVideosDto? = null,
    @SerialName("external_ids") val externalIds: TmdbExternalIdsDto? = null,
    @SerialName("imdb_id") val imdbId: String? = null,
    @SerialName("content_ratings") val contentRatings: TmdbContentRatingsDto? = null,
    @SerialName("release_dates") val releaseDates: TmdbReleaseDatesDto? = null,
    val images: TmdbImageSetDto? = null,
) {
    val displayTitle: String? get() = title ?: name
    val names: List<String> get() = listOfNotNull(title, name, originalTitle, originalName).distinct()
    val year: Int? get() = (releaseDate ?: firstAirDate)?.take(4)?.toIntOrNull()
    val isAnimation: Boolean get() = TMDB_ANIMATION in genreIds || genres.any { it.id == TMDB_ANIMATION }
}

private const val TMDB_ANIMATION = 16
private val TMDB_TALK = setOf(10763, 10767)

@Serializable
data class TmdbGenreDto(val id: Int, val name: String = "")

@Serializable
data class TmdbSearchDto(val results: List<TmdbTitleDto> = emptyList())

@Serializable
data class TmdbFindDto(
    @SerialName("movie_results") val movieResults: List<TmdbTitleDto> = emptyList(),
    @SerialName("tv_results") val tvResults: List<TmdbTitleDto> = emptyList(),
)

@Serializable
data class TmdbReviewPageDto(
    val results: List<TmdbReviewDto> = emptyList(),
    @SerialName("total_results") val totalResults: Int = 0,
)

@Serializable
data class TmdbReviewDto(
    val id: String,
    val author: String = "",
    @SerialName("author_details") val authorDetails: TmdbAuthorDto? = null,
    val content: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    val url: String? = null,
)

@Serializable
data class TmdbAuthorDto(
    val name: String? = null,
    val username: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val rating: Double? = null,
)

@Serializable
data class TmdbTvAiringDto(
    val id: Int,
    val status: String? = null,
    @SerialName("next_episode_to_air") val nextEpisode: TmdbEpisodeDto? = null,
    @SerialName("last_episode_to_air") val lastEpisode: TmdbEpisodeDto? = null,
)

@Serializable
data class TmdbSeasonDto(
    val episodes: List<TmdbEpisodeDto> = emptyList(),
    val name: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("season_number") val seasonNumber: Int = 0,
)

@Serializable
data class TmdbSeasonSummaryDto(
    @SerialName("season_number") val seasonNumber: Int = 0,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("air_date") val airDate: String? = null,
    @SerialName("episode_count") val episodeCount: Int = 0,
    @SerialName("poster_path") val posterPath: String? = null,
) {
    val year: Int? get() = airDate?.take(4)?.toIntOrNull()
}

@Serializable
data class TmdbEpisodeDto(
    @SerialName("air_date") val airDate: String? = null,
    @SerialName("episode_number") val episodeNumber: Int = 0,
    @SerialName("season_number") val seasonNumber: Int = 0,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("still_path") val stillPath: String? = null,
    val runtime: Int? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
)

@Serializable
data class TmdbImageSetDto(val logos: List<TmdbLogoDto> = emptyList())

@Serializable
data class TmdbLogoDto(
    @SerialName("file_path") val filePath: String = "",
    @SerialName("iso_639_1") val language: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("vote_count") val voteCount: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
)

@Serializable
data class TmdbCreditsDto(val cast: List<TmdbCastDto> = emptyList(), val crew: List<TmdbCrewDto> = emptyList())

@Serializable
data class TmdbCrewDto(
    val id: Int = 0,
    val name: String = "",
    val job: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
private data class TmdbPeopleDto(val results: List<TmdbPersonDto> = emptyList())

@Serializable
data class TmdbPersonDto(
    val id: Int,
    val name: String = "",
    @SerialName("known_for_department") val department: String? = null,
    val popularity: Double = 0.0,
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
data class TmdbPersonCreditsDto(
    val cast: List<TmdbPersonCreditDto> = emptyList(),
    val crew: List<TmdbPersonCreditDto> = emptyList(),
)

@Serializable
data class TmdbPersonCreditDto(
    val id: Int,
    @SerialName("media_type") val mediaType: String = "movie",
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("genre_ids") val genreIds: List<Int> = emptyList(),
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    @SerialName("vote_count") val voteCount: Int = 0,
    val character: String? = null,
    val department: String? = null,
    val job: String? = null,
) {
    val names: List<String> get() = listOfNotNull(title, name, originalTitle, originalName).filter { it.isNotBlank() }.distinct()
    val year: Int? get() = (releaseDate ?: firstAirDate)?.take(4)?.toIntOrNull()
    val isAnimation: Boolean get() = TMDB_ANIMATION in genreIds
    val isTalk: Boolean get() = genreIds.any { it in TMDB_TALK }
}

@Serializable
data class TmdbCastDto(
    val id: Int = 0,
    val name: String = "",
    val character: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    val order: Int = 0,
)

@Serializable
data class TmdbAggregateCreditsDto(val cast: List<TmdbAggregateCastDto> = emptyList())

@Serializable
data class TmdbAggregateCastDto(
    val id: Int = 0,
    val name: String = "",
    @SerialName("profile_path") val profilePath: String? = null,
    val roles: List<TmdbRoleDto> = emptyList(),
    val order: Int = 0,
)

@Serializable
data class TmdbRoleDto(val character: String? = null, @SerialName("episode_count") val episodeCount: Int = 0)

@Serializable
data class TmdbVideosDto(val results: List<TmdbVideoDto> = emptyList())

@Serializable
data class TmdbVideoDto(
    val key: String = "",
    val site: String = "",
    val type: String = "",
    val official: Boolean = false,
    @SerialName("iso_639_1") val language: String? = null,
)

@Serializable
data class TmdbExternalIdsDto(@SerialName("imdb_id") val imdbId: String? = null)

@Serializable
data class TmdbContentRatingsDto(val results: List<TmdbContentRatingDto> = emptyList())

@Serializable
data class TmdbContentRatingDto(@SerialName("iso_3166_1") val country: String = "", val rating: String = "")

@Serializable
data class TmdbReleaseDatesDto(val results: List<TmdbReleaseCountryDto> = emptyList())

@Serializable
data class TmdbReleaseCountryDto(
    @SerialName("iso_3166_1") val country: String = "",
    @SerialName("release_dates") val releaseDates: List<TmdbReleaseDateDto> = emptyList(),
)

@Serializable
data class TmdbReleaseDateDto(val certification: String = "")

object TmdbImages {
    private const val BASE = "https://image.tmdb.org/t/p/"
    fun poster(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let { "${BASE}w342$it" }
    fun backdrop(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let { "${BASE}w1280$it" }
    fun still(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let { "${BASE}w300$it" }
    fun profile(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let { "${BASE}w185$it" }

    fun logo(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let { "${BASE}original$it" }

    fun isTmdb(url: String?): Boolean = url?.startsWith(BASE) == true

    fun backdropFor(url: String, widthPx: Int): String {
        if (!isTmdb(url)) return url
        val size = if (widthPx > 1280) "original" else "w1280"
        return BASE + size + url.removePrefix(BASE).dropWhile { it != '/' }
    }
}
