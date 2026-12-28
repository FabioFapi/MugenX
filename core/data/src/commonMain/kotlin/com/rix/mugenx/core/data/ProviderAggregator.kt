package com.rix.mugenx.core.data

import com.rix.mugenx.core.providerapi.SearchFilter
import com.rix.mugenx.core.model.CatalogNode
import com.rix.mugenx.core.model.HomeSection
import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.model.ProviderCatalog
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.ProviderCapability
import com.rix.mugenx.core.resources.LocalizedException
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.jetbrains.compose.resources.getString

/**
 * Fans search, Home section and release calendar requests out to every enabled provider
 * concurrently and routes details, links and paging back to the provider that owns each item.
 */

private const val CalendarTimeoutMs = 30_000L

private const val MaxCatalogSections = 6

data class ProviderCalendar(
    val providerId: String,
    val providerName: String,
    val result: Result<List<ScheduledRelease>>,
)

data class ProviderSearchResult(
    val providerId: String,
    val providerName: String,
    val result: Result<PagedResult<MediaItem>>,
)

data class SearchableProvider(val id: String, val name: String, val filters: List<SearchFilter> = emptyList())

class ProviderAggregator(
    private val registry: ProviderRegistry,
) {
    suspend fun awaitInstalled() {
        registry.installedLoaded.first { it }
    }

    fun searchableProviders(): Flow<List<SearchableProvider>> = registry.enabledProvidersFlow().map { providers ->
        providers
            .filter { ProviderCapability.METADATA_SEARCH in it.metadata.capabilities }
            .map { SearchableProvider(it.metadata.id, it.metadata.displayName, runCatching { it.searchFilters() }.getOrDefault(emptyList())) }
    }

    fun searchAll(
        query: SearchQuery,
        providerIds: Set<String> = emptySet(),
        providerFilters: Map<String, Map<String, Set<String>>> = emptyMap(),
    ): Flow<ProviderSearchResult> = channelFlow {
        val providers = registry.enabledProvidersFlow().first()
            .filter { ProviderCapability.METADATA_SEARCH in it.metadata.capabilities }
            .filter { providerIds.isEmpty() || it.metadata.id in providerIds }
        providers.map { provider ->
            launch {
                val result = runCatching { provider.search(query.copy(filters = providerFilters[provider.metadata.id].orEmpty())) }
                send(ProviderSearchResult(provider.metadata.id, provider.metadata.displayName, result))
            }
        }.joinAll()
    }

    private val catalogs = mutableMapOf<String, ProviderCatalog>()
    private val catalogsLock = Mutex()

    suspend fun catalogOf(providerId: String): ProviderCatalog? {
        catalogsLock.withLock { catalogs[providerId] }?.let { return it }
        val provider = registry.enabledProvidersFlow().first().firstOrNull { it.metadata.id == providerId } ?: return null
        val own = try {
            provider.catalog()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        val catalog = own?.takeIf { it.nodes.isNotEmpty() || it.browseAll } ?: catalogFromFilters(runCatching { provider.searchFilters() }.getOrDefault(emptyList()))
        if (catalog.nodes.isNotEmpty() || catalog.browseAll) catalogsLock.withLock { catalogs[providerId] = catalog }
        return catalog
    }

    suspend fun browse(providerId: String, filters: Map<String, Set<String>>, page: Int): PagedResult<MediaItem> =
        searchProvider(providerId, SearchQuery(text = "", page = page, filters = filters))

    suspend fun searchProvider(providerId: String, query: SearchQuery): PagedResult<MediaItem> {
        val provider = registry.all().firstOrNull { it.metadata.id == providerId }
            ?: throw LocalizedException(Res.string.provider_error_unavailable, providerId)
        return provider.search(query)
    }

    suspend fun homeSectionDefs(providerId: String): List<HomeSectionDef> {
        val provider = homeProvider(providerId) ?: return emptyList()
        return tryOrNull { provider.homeSections() }.orEmpty().distinctBy { it.id }
    }

    fun homeSections(providerId: String, defs: List<HomeSectionDef>): Flow<List<HomeSection>> = flow {
        val provider = homeProvider(providerId) ?: return@flow
        emitAll(homeSectionsAsTheyLoad(provider, defs))
    }

    private suspend fun homeProvider(providerId: String) = registry.enabledProvidersFlow().first()
        .firstOrNull { it.metadata.id == providerId && ProviderCapability.HOME_SECTIONS in it.metadata.capabilities }

    suspend fun homeCatalogOf(providerId: String): List<MediaItem> = coroutineScope {
        val provider = registry.enabledProvidersFlow().first().firstOrNull { it.metadata.id == providerId }
            ?: return@coroutineScope emptyList()
        if (ProviderCapability.HOME_SECTIONS !in provider.metadata.capabilities) return@coroutineScope emptyList()
        val defs = runCatching { provider.homeSections() }.getOrDefault(emptyList()).take(MaxCatalogSections)
        defs.map { def -> async { runCatching { provider.loadHomeSection(def.id, 1).items }.getOrDefault(emptyList()) } }
            .awaitAll()
            .flatten()
            .distinctBy { it.id }
    }

    fun calendarProviders(): Flow<List<SearchableProvider>> = registry.enabledProvidersFlow().map { providers ->
        providers
            .filter { ProviderCapability.RELEASE_CALENDAR in it.metadata.capabilities }
            .map { SearchableProvider(it.metadata.id, it.metadata.displayName) }
    }

    suspend fun releaseCalendar(fromEpochMillis: Long, toEpochMillis: Long): List<ProviderCalendar> = coroutineScope {
        registry.enabledProvidersFlow().first()
            .filter { ProviderCapability.RELEASE_CALENDAR in it.metadata.capabilities }
            .map { provider ->
                async {
                    val result = runCatching {
                        withTimeout(CalendarTimeoutMs) { provider.releaseCalendar(fromEpochMillis, toEpochMillis) }
                            .filter { it.airingAtEpochMillis in fromEpochMillis until toEpochMillis }
                    }
                    ProviderCalendar(provider.metadata.id, provider.metadata.displayName, result)
                }
            }
            .awaitAll()
    }

    suspend fun releaseCalendarOf(providerId: String, fromEpochMillis: Long, toEpochMillis: Long): Result<List<ScheduledRelease>>? {
        val provider = registry.enabledProvidersFlow().first().firstOrNull { it.metadata.id == providerId } ?: return null
        if (ProviderCapability.RELEASE_CALENDAR !in provider.metadata.capabilities) return null
        return runCatching {
            withTimeout(CalendarTimeoutMs) { provider.releaseCalendar(fromEpochMillis, toEpochMillis) }
                .filter { it.airingAtEpochMillis in fromEpochMillis until toEpochMillis }
        }
    }

    suspend fun loadHomeSectionPage(providerId: String, sectionId: String, page: Int): PagedResult<MediaItem> {
        val provider = registry.all().firstOrNull { it.metadata.id == providerId }
            ?: throw LocalizedException(Res.string.provider_error_unavailable, providerId)
        return provider.sectionPage(sectionId, page)
    }

    suspend fun loadDetails(item: MediaItem): MediaDetails {
        val provider = registry.all().firstOrNull { it.metadata.id == item.sourceProviderId }
            ?: throw LocalizedException(Res.string.provider_error_unavailable, item.sourceProviderId)
        return provider.loadDetails(item)
    }

    suspend fun loadLinks(item: MediaItem): List<PlaybackSource> {
        val provider = registry.all().firstOrNull { it.metadata.id == item.sourceProviderId }
            ?: return listOf(PlaybackSource.Unplayable(getString(Res.string.provider_error_unavailable, item.sourceProviderId)))
        return runCatching { provider.loadLinks(item) }
            .getOrElse { listOf(PlaybackSource.Unplayable(UiText.from(it, Res.string.error_network).resolve())) }
    }
}

internal fun catalogFromFilters(filters: List<SearchFilter>): ProviderCatalog = ProviderCatalog(
    nodes = filters.filter { it.options.isNotEmpty() }.map { filter ->
        CatalogNode(
            id = filter.id,
            label = filter.label,
            children = filter.options.map { option -> CatalogNode(option.id, option.label, mapOf(filter.id to setOf(option.id))) },
        )
    },
)

fun catalogPath(nodes: List<CatalogNode>, path: List<String>): List<CatalogNode>? {
    var level = nodes
    return path.map { id -> (level.firstOrNull { it.id == id } ?: return null).also { level = it.children } }
}

fun List<CatalogNode>.mergedFilters(): Map<String, Set<String>> =
    fold(emptyMap()) { merged, node -> merged + node.filters }
