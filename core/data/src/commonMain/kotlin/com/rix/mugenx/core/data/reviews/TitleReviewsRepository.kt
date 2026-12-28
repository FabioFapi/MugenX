@file:OptIn(ExperimentalTime::class)

package com.rix.mugenx.core.data.reviews

import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.anilist.AniListReviewInfo
import com.rix.mugenx.core.data.anilist.AniListTitles
import com.rix.mugenx.core.data.myanimelist.JikanReviews
import com.rix.mugenx.core.data.myanimelist.JikanApi
import com.rix.mugenx.core.data.myanimelist.MyAnimeListApi
import com.rix.mugenx.core.data.myanimelist.MyAnimeListScore
import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import com.rix.mugenx.core.data.tmdb.TmdbNotFoundException
import com.rix.mugenx.core.data.tmdb.TmdbReviewDto
import com.rix.mugenx.core.data.tmdb.TmdbReviewPageDto
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.data.tmdb.TmdbTitleMatcher
import com.rix.mugenx.core.data.tmdb.TmdbTitleDto
import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Ratings and reviews of a title from any extension.
 *
 * Ratings ([TitleRatings]): the users' score on every platform that knows the title, each on its
 * own: AniList and MyAnimeList by exact id (the extension's, or the MyAnimeList id AniList gives)
 * and TMDB. [chosen] picks the one to show, or the mean of two, the same as in lists.
 *
 * Reviews come from every source that has some, listed in [orderSources] order:
 * - AniList, for anime whose extension gives an AniList or MyAnimeList id (exact match by id);
 * - MyAnimeList, for the same anime, through Jikan ([JikanApi]: MyAnimeList's own API has no
 *   reviews, it only gives the score);
 * - TMDB (with a key), for films and series, never for anime: the title is tied to TMDB with the first piece of data
 *   that works, in order TMDB id, IMDb id, AniList titles, plain title and year.
 * So anime have AniList and MyAnimeList, films and series TMDB. The screen shows the
 * first and lets the user switch to the others.
 * Results (also "nothing found") are kept in memory for the session, unless a platform did not answer.
 */

enum class ReviewSource(val label: String) { ANILIST("AniList"), MYANIMELIST("MyAnimeList"), TMDB("TMDB") }

data class TitleRating(
    val source: ReviewSource,
    val score: Double,
    val voteCount: Int,
    val pageUrl: String,
    val averagedWith: ReviewSource? = null,
)

data class TitleRatings(val ratings: List<TitleRating>, val selected: Int = 0) {
    val main: TitleRating get() = ratings[selected]
}

data class TitleReviews(
    val source: ReviewSource,
    val score: Double?,
    val voteCount: Int,
    val reviews: List<TitleReview>,
    val totalReviews: Int,
    val pageUrl: String,
    val reviewsUrl: String,
    val matchedTitle: String? = null,
    val matchedYear: Int? = null,
)

data class ReviewsLookup(val ratings: TitleRatings?, val sources: List<TitleReviews>, val complete: Boolean) {
    val best: TitleReviews? get() = sources.firstOrNull()
}

private data class ReviewsResult(val ratings: TitleRatings?, val sources: List<TitleReviews>)

internal fun orderSources(sources: List<TitleReviews>): List<TitleReviews> =
    sources
        .filter { it.score != null || it.reviews.isNotEmpty() }
        .sortedWith(compareBy<TitleReviews> { it.reviews.isEmpty() }.thenBy { it.source.ordinal })

data class TitleReview(
    val id: String,
    val author: String,
    val avatarUrl: String?,
    val rating: Double?,
    val summary: String?,
    val content: String,
    val createdAtMillis: Long?,
    val url: String?,
)

class TitleReviewsRepository(
    private val tmdb: TmdbApi,
    private val aniList: AniListApi,
    private val myAnimeList: MyAnimeListApi,
    private val jikan: JikanApi,
    private val ratings: RatingsRepository,
) {
    private val matcher = TmdbTitleMatcher(tmdb)
    private val mutex = Mutex()
    private val cache = LinkedHashMap<String, ReviewsResult>()

    private val idCache = LinkedHashMap<String, ExternalIds>()

    suspend fun withAnimeIds(details: MediaDetails): MediaDetails {
        val item = details.item
        if (item.type != MediaType.ANIME) return details
        if (details.externalIds.aniList != null || details.externalIds.myAnimeList != null) return details
        val key = "${item.sourceProviderId}/${item.id}"
        mutex.withLock { idCache[key] }?.let { return details.copy(externalIds = it) }
        val query = TmdbMatching.cleanTitle(item.title)
        val wanted = TmdbMatching.Wanted(
            titles = listOf(item.title, query).distinct(),
            year = item.year,
            animation = true,
        )
        val candidates = runCatching { aniList.searchScores(listOf(query)).firstOrNull().orEmpty() }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull() ?: return details
        val match = AniListMatching.best(candidates, query, wanted) ?: return details
        val ids = details.externalIds.copy(aniList = match.id, myAnimeList = match.malId)
        mutex.withLock {
            idCache[key] = ids
            if (idCache.size > CACHE_SIZE) idCache.remove(idCache.keys.first())
        }
        return details.copy(externalIds = ids)
    }

    suspend fun reviews(details: MediaDetails, language: String): ReviewsLookup {
        val key = "${details.item.sourceProviderId}/${details.item.id}/${details.item.type}/$language"
        mutex.withLock { cache[key]?.let { return ReviewsLookup(it.ratings, it.sources, complete = true) } }
        val (result, complete) = load(details, language)
        if (complete) {
            mutex.withLock {
                cache[key] = result
                if (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
            }
        }
        return ReviewsLookup(result.ratings, result.sources, complete)
    }

    private suspend fun load(details: MediaDetails, language: String): Pair<ReviewsResult, Boolean> = coroutineScope {
        val ids = details.externalIds
        val aniResult = if (ids.aniList != null || ids.myAnimeList != null) {
            runCatching { aniList.reviewInfo(ids.aniList, ids.myAnimeList) }
                .onFailure { if (it is CancellationException) throw it }
        } else Result.success(null)
        val aniInfo = aniResult.getOrNull()
        val malId = ids.myAnimeList ?: aniInfo?.malId
        val malDeferred = async {
            if (myAnimeList.enabled && malId != null) {
                runCatching { myAnimeList.score(malId) }.onFailure { if (it is CancellationException) throw it }
            } else Result.success(null)
        }
        val malReviewsDeferred = async {
            if (malId != null) {
                runCatching { jikan.reviews(malId) }.onFailure { if (it is CancellationException) throw it }
            } else Result.success(null)
        }
        val usesTmdb = tmdb.enabled && details.item.type != MediaType.ANIME
        val tmdbResult = if (usesTmdb) {
            runCatching { loadTmdb(details, language, aniInfo?.titles) }
                .onFailure { if (it is CancellationException) throw it }
        } else Result.success(null)
        val tmdbReviews = tmdbResult.getOrNull()?.reviews
        val malResult = malDeferred.await()
        val malReviewsResult = malReviewsDeferred.await()
        val complete = aniResult.isSuccess && tmdbResult.isSuccess && tmdbResult.getOrNull()?.complete != false &&
            malResult.isSuccess && malReviewsResult.isSuccess

        val tmdbRating = tmdbReviews?.takeIf { it.voteCount >= MIN_TMDB_VOTES }?.score
            ?.let { TitleRating(ReviewSource.TMDB, it, tmdbReviews.voteCount, tmdbReviews.pageUrl) }
        val found = listOfNotNull(aniInfo?.toRating(), malResult.getOrNull()?.toRating(), tmdbRating)
        val titleRatings = found.takeIf { it.isNotEmpty() }?.let(::TitleRatings)

        val answered = buildSet {
            val hasAnimeId = ids.aniList != null || ids.myAnimeList != null
            if (hasAnimeId && aniResult.isSuccess) add(ReviewSource.ANILIST)
            if (hasAnimeId && aniResult.isSuccess && malResult.isSuccess && myAnimeList.enabled) add(ReviewSource.MYANIMELIST)
            if (usesTmdb && tmdbResult.isSuccess) add(ReviewSource.TMDB)
        }
        ratings.putExact(details.item, answered.associateWith { source -> found.find { it.source == source }?.score }, malId)

        val malReviews = malReviewsResult.getOrNull()?.let { malId?.let { id -> it.toTitleReviews(id, malResult.getOrNull()) } }
        val sources = orderSources(listOfNotNull(aniInfo?.toTitleReviews(), malReviews, tmdbReviews))
        ReviewsResult(titleRatings, sources) to complete
    }

    private fun AniListReviewInfo.toRating(): TitleRating? = averageScore?.takeIf { it > 0 }?.let {
        TitleRating(ReviewSource.ANILIST, it / 10.0, scoreCount, siteUrl ?: "https://anilist.co/anime/$mediaId")
    }

    private fun MyAnimeListScore.toRating(): TitleRating? = mean?.let { TitleRating(ReviewSource.MYANIMELIST, it, scoringUsers, pageUrl) }

    private fun JikanReviews.toTitleReviews(malId: Int, score: MyAnimeListScore?): TitleReviews {
        val page = "https://myanimelist.net/anime/$malId"
        return TitleReviews(
            source = ReviewSource.MYANIMELIST,
            score = score?.mean,
            voteCount = score?.scoringUsers ?: 0,
            reviews = reviews.map { r ->
                TitleReview(
                    id = "mal-${r.id}",
                    author = r.author.ifBlank { "MyAnimeList" },
                    avatarUrl = r.avatarUrl,
                    rating = r.score?.toDouble(),
                    summary = null,
                    content = ReviewText.clean(r.text),
                    createdAtMillis = r.dateIso?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() },
                    url = r.url,
                )
            }.filter { it.content.isNotBlank() },
            totalReviews = total,
            pageUrl = page,
            reviewsUrl = "$page/reviews",
        )
    }

    private fun AniListReviewInfo.toTitleReviews(): TitleReviews {
        val page = siteUrl ?: "https://anilist.co/anime/$mediaId"
        return TitleReviews(
            source = ReviewSource.ANILIST,
            score = averageScore?.takeIf { it > 0 }?.div(10.0),
            voteCount = scoreCount,
            reviews = reviews.map { r ->
                TitleReview(
                    id = "anilist-${r.id}",
                    author = r.userName,
                    avatarUrl = r.userAvatar,
                    rating = r.score?.takeIf { it > 0 }?.div(10.0),
                    summary = r.summary?.trim()?.takeIf { it.isNotEmpty() },
                    content = ReviewText.clean(r.body),
                    createdAtMillis = r.createdAtSeconds?.times(1000),
                    url = r.siteUrl,
                )
            }.filter { it.content.isNotBlank() || it.summary != null },
            totalReviews = maxOf(totalReviews, reviews.size),
            pageUrl = page,
            reviewsUrl = "$page/reviews",
        )
    }

    private class TmdbReviews(val reviews: TitleReviews, val complete: Boolean)

    private suspend fun reviewPage(kind: TmdbKind, id: Int, language: String?): Result<TmdbReviewPageDto> =
        try {
            Result.success(tmdb.reviews(kind, id, language))
        } catch (_: TmdbNotFoundException) {
            Result.success(TmdbReviewPageDto())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    private suspend fun loadTmdb(details: MediaDetails, language: String, aniTitles: AniListTitles?): TmdbReviews? {
        val (kind, title) = matchTmdb(details, language, aniTitles) ?: return null
        return coroutineScope {
            val local = async { reviewPage(kind, title.id, language) }
            val all = async { reviewPage(kind, title.id, null) }
            val pages = listOf(local.await(), all.await())
            val (localPage, allPage) = pages.map { it.getOrNull() }
            val reviews = (localPage?.results.orEmpty() + allPage?.results.orEmpty())
                .distinctBy { it.id }
                .map { it.toReview() }
                .filter { it.content.isNotBlank() }
            val page = "https://www.themoviedb.org/${kind.path}/${title.id}"
            val found = TitleReviews(
                source = ReviewSource.TMDB,
                score = title.voteAverage?.takeIf { title.voteCount > 0 && it > 0 },
                voteCount = title.voteCount,
                reviews = reviews,
                totalReviews = maxOf(allPage?.totalResults ?: 0, reviews.size),
                pageUrl = page,
                reviewsUrl = "$page/reviews",
                matchedTitle = title.displayTitle ?: details.item.title,
                matchedYear = title.year,
            )
            TmdbReviews(found, complete = pages.all { it.isSuccess })
        }
    }

    private suspend fun matchTmdb(details: MediaDetails, language: String, aniTitles: AniListTitles?): Pair<TmdbKind, TmdbTitleDto>? =
        matcher.match(details, language, aniTitles)

    private companion object {
        const val CACHE_SIZE = 64
    }
}

private fun TmdbReviewDto.toReview(): TitleReview {
    val details = authorDetails
    return TitleReview(
        id = "tmdb-$id",
        author = details?.name?.takeIf { it.isNotBlank() } ?: author.ifBlank { details?.username.orEmpty() },
        avatarUrl = details?.avatarPath?.let(::tmdbAvatarUrl),
        rating = details?.rating?.takeIf { it > 0 },
        summary = null,
        content = ReviewText.clean(content),
        createdAtMillis = createdAt?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() },
        url = url,
    )
}

private fun tmdbAvatarUrl(path: String): String? = when {
    path.isBlank() -> null
    path.startsWith("/http") -> path.removePrefix("/")
    path.startsWith("http") -> path
    else -> "https://image.tmdb.org/t/p/w185$path"
}
