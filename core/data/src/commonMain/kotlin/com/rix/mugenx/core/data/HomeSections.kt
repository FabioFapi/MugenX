package com.rix.mugenx.core.data

import com.rix.mugenx.core.model.HomeSection
import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.providerapi.ContentProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The Home sections of [providers] as they load, so the Home shows the first shelf as soon as it
 * is there instead of waiting for the slowest one (a provider with filter shelves makes several
 * requests, and a site may answer one at a time). Every emission is the whole list known so far,
 * providers in the order given; the first one is empty, and a provider with nothing to show ends
 * the flow with what it already had.
 *
 * Shelves never jump: within a provider a section is shown only once the ones before it have
 * loaded or failed, so a slow "Popular" is not overtaken by a quick "Comedy" that is then pushed
 * down when it arrives (and the featured title, taken from the first shelf, does not change).
 * A section that fails or is empty is left out.
 */
internal fun homeSectionsAsTheyLoad(providers: List<ContentProvider>): Flow<List<HomeSection>> {
    if (providers.isEmpty()) return flowOf(emptyList())
    return combine(providers.map { provider -> providerSections(provider).onStart { emit(emptyList()) } }) { perProvider ->
        perProvider.flatMap { it }
    }
}

private fun providerSections(provider: ContentProvider): Flow<List<HomeSection>> = channelFlow {
    val defs = tryOrNull { provider.homeSections() }.orEmpty()
    val loaded = arrayOfNulls<HomeSection>(defs.size)
    val done = BooleanArray(defs.size)
    val lock = Mutex()
    var shown = 0
    defs.forEachIndexed { index, def ->
        launch {
            val section = loadSection(provider, def)
            lock.withLock {
                loaded[index] = section
                done[index] = true
                var prefix = 0
                while (prefix < done.size && done[prefix]) prefix++
                val ready = loaded.take(prefix).filterNotNull()
                if (ready.size > shown) {
                    shown = ready.size
                    send(ready)
                }
            }
        }
    }
}

private suspend fun loadSection(provider: ContentProvider, def: HomeSectionDef): HomeSection? {
    val page = tryOrNull { provider.loadHomeSection(def.id, 1) }?.takeIf { it.items.isNotEmpty() } ?: return null
    return HomeSection(
        id = def.id,
        title = def.title,
        items = page.items,
        providerId = provider.metadata.id,
        hasMore = page.hasMore,
    )
}

private suspend fun <T> tryOrNull(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Throwable) {
    null
}
