package com.rix.mugenx.core.data.people

import com.rix.mugenx.core.common.currentLocaleTag
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.ProviderSearchResult
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.model.PersonCredit
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.model.SourceMatch
import com.rix.mugenx.core.model.TitleSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Looks for the title of a credit in every enabled source, with its names one after the other
 * (local, English, original, other local ones) until one is found; an answer under any of the
 * names counts. The sources do not wait for each other: the matches come out as they are found,
 * and once there is one the others have little time left. Sources that fail or are too slow are
 * only counted.
 */
class SourceTitleFinder(
    private val aggregator: ProviderAggregator,
    private val tmdb: TmdbApi,
) {
    fun find(credit: PersonCredit): Flow<TitleSearch> = findTitle(
        credit = credit,
        sources = { aggregator.searchableProviders().first().map { it.id }.toSet() },
        withMoreNames = { withOtherNames(tmdb, it) },
        ask = { title, sources -> aggregator.searchAll(SearchQuery(title), sources) },
    )
}

internal suspend fun withOtherNames(tmdb: TmdbApi, credit: PersonCredit): PersonCredit {
    val id = credit.tmdbId ?: return credit
    val locale = currentLocaleTag()
    if (!tmdb.enabled || locale.startsWith("en")) return credit
    val kind = if (credit.isMovie) TmdbKind.MOVIE else TmdbKind.TV
    val (english, local) = coroutineScope {
        val english = async { orEmpty { listOfNotNull(tmdb.details(kind, id, ENGLISH).displayTitle) } }
        val local = async { orEmpty { tmdb.alternativeTitles(kind, id, region = locale.substringAfterLast('-')) } }
        english.await() to local.await()
    }
    val names = listOf(credit.title) + english + credit.titles + local
    return credit.copy(titles = names.filter { it.isNotBlank() }.distinct())
}

private suspend fun orEmpty(load: suspend () -> List<String>): List<String> = try {
    load()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    emptyList()
}

internal fun findTitle(
    credit: PersonCredit,
    sources: suspend () -> Set<String>,
    withMoreNames: suspend (PersonCredit) -> PersonCredit,
    ask: (title: String, sources: Set<String>) -> Flow<ProviderSearchResult>,
): Flow<TitleSearch> = channelFlow {
    var search = TitleSearch(credit)
    send(search)
    val left = sources().toMutableSet()
    if (left.isEmpty()) {
        send(search.copy(searching = false, noSources = true))
        return@channelFlow
    }
    val wanted = withMoreNames(credit)
    val names = PeopleMatching.namesToTry(wanted.titles)
    val answers = Channel<SourceAnswer>(Channel.UNLIMITED)
    val workers = CoroutineScope(currentCoroutineContext().minusKey(Job) + SupervisorJob())
    var failed = 0
    try {
        left.forEach { source -> workers.launch { answers.send(askSource(source, wanted, names, ask)) } }
        var deadline = TimeSource.Monotonic.markNow() + MAX_WAIT
        while (left.isNotEmpty()) {
            val answer = withTimeoutOrNull(-deadline.elapsedNow()) { answers.receive() } ?: break
            left -= answer.source
            if (answer.failed) failed++
            if (answer.matches.isEmpty()) continue
            if (search.matches.isEmpty()) deadline = minOf(deadline, TimeSource.Monotonic.markNow() + WAIT_FOR_OTHERS)
            search = search.copy(matches = search.matches + answer.matches)
            send(search)
        }
    } finally {
        workers.cancel()
    }
    send(search.copy(searching = false, failedSources = failed + left.size))
}

private class SourceAnswer(val source: String, val matches: List<SourceMatch>, val failed: Boolean)

private suspend fun askSource(
    source: String,
    wanted: PersonCredit,
    names: List<String>,
    ask: (title: String, sources: Set<String>) -> Flow<ProviderSearchResult>,
): SourceAnswer {
    var failed = false
    for (name in names) {
        val answer = try {
            ask(name, setOf(source)).firstOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val page = answer?.result?.getOrNull()
        failed = page == null
        if (page == null) continue
        val found = PeopleMatching.bestItems(wanted, page.items)
            .ifEmpty { listOfNotNull(PeopleMatching.onlyItem(wanted, name, page.items)) }
        if (found.isNotEmpty()) return SourceAnswer(source, found.map { SourceMatch(it, answer.providerName) }, failed = false)
    }
    return SourceAnswer(source, emptyList(), failed)
}

private const val ENGLISH = "en-US"
private val MAX_WAIT = 20.seconds
private val WAIT_FOR_OTHERS = 3.seconds
