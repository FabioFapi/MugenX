package com.rix.mugenx.core.data

import com.rix.mugenx.core.model.HomeSection
import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.providerapi.ContentProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The Home sections of a provider as they load ([defs] is the group being asked for), so the Home
 * shows the first shelf as soon as it is there instead of waiting for the slowest one (a provider
 * with filter shelves makes several requests, and a site may answer one at a time). Every emission
 * is the whole list known so far; the first one is empty.
 *
 * Shelves never jump: a section is shown only once the ones before it have loaded or failed, so a
 * slow "Popular" is not overtaken by a quick "Comedy" that is then pushed down when it arrives
 * (and the featured title, taken from the first shelf, does not change). A section that fails or
 * is empty is left out.
 *
 * A section is ranked when its order is a chart: the popular list of an APK extension, the only
 * one known to be so whatever the extension.
 */
internal fun homeSectionsAsTheyLoad(provider: ContentProvider, defs: List<HomeSectionDef>): Flow<List<HomeSection>> = channelFlow {
    send(emptyList())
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
    val page = tryOrNull { provider.sectionPage(def.id, 1) }?.takeIf { it.items.isNotEmpty() } ?: return null
    return HomeSection(
        id = def.id,
        title = def.title,
        items = page.items,
        providerId = provider.metadata.id,
        hasMore = page.hasMore,
        ranked = provider.metadata.id.startsWith(APK_PROVIDER_PREFIX) && def.id == APK_POPULAR_SECTION,
    )
}

internal suspend fun <T> tryOrNull(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Throwable) {
    null
}

private const val APK_PROVIDER_PREFIX = "apk:"
private const val APK_POPULAR_SECTION = "popular"
