package com.rix.mugenx.core.data

import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.PROVIDER_API_VERSION
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.ProviderCapability
import com.rix.mugenx.core.providerapi.ProviderMetadata
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeSectionsTest {

    private fun item(provider: String, id: String) =
        MediaItem(id, provider, MediaType.ANIME, id, posterUrl = null, backdropUrl = null, year = null)

    private class FakeProvider(
        val id: String,
        val sections: List<String>,
        val gates: Map<String, CompletableDeferred<Unit>> = emptyMap(),
        val failing: Set<String> = emptySet(),
        val empty: Set<String> = emptySet(),
    ) : ContentProvider {
        override val metadata = ProviderMetadata(id, id, setOf(ProviderCapability.HOME_SECTIONS), apiVersion = PROVIDER_API_VERSION)

        override suspend fun homeSections(): List<HomeSectionDef> {
            return sections.map { HomeSectionDef(it, "$it on $id") }
        }

        override suspend fun loadHomeSection(sectionId: String, page: Int): PagedResult<MediaItem> {
            gates[sectionId]?.await()
            if (sectionId in failing) error("down")
            val items = if (sectionId in empty) emptyList() else listOf(
                MediaItem("$sectionId-1", id, MediaType.ANIME, "$sectionId-1", null, null, null),
            )
            return PagedResult(items, page, hasMore = false)
        }

        override suspend fun search(query: SearchQuery) = PagedResult<MediaItem>(emptyList(), 1, false)
        override suspend fun loadDetails(item: MediaItem): MediaDetails = error("unused")
        override suspend fun loadLinks(item: MediaItem): List<PlaybackSource> = emptyList()
    }

    private fun ids(list: List<com.rix.mugenx.core.model.HomeSection>) = list.map { it.id }

    private fun sections(provider: FakeProvider) = homeSectionsAsTheyLoad(provider, provider.sections.map { HomeSectionDef(it, it) })

    @Test
    fun `everything that loads ends up in the last emission, in order`() = runBlocking {
        val last = sections(FakeProvider("p", listOf("popular", "latest", "comedy"))).last()
        assertEquals(listOf("popular", "latest", "comedy"), ids(last))
        assertEquals(listOf("p", "p", "p"), last.map { it.providerId })
    }

    @Test
    fun `a quick shelf waits for the slower ones before it`() = runBlocking {
        val popular = CompletableDeferred<Unit>()
        val provider = FakeProvider("p", listOf("popular", "comedy"), gates = mapOf("popular" to popular))
        val seen = mutableListOf<List<String>>()
        val collecting = async { sections(provider).collect { seen += ids(it) } }
        delay(100)
        assertEquals(listOf(emptyList()), seen)
        popular.complete(Unit)
        withTimeout(5_000) { collecting.await() }
        assertEquals(listOf(emptyList(), listOf("popular", "comedy")), seen.distinct())
    }

    @Test
    fun `the Home grows shelf by shelf`() = runBlocking {
        val latest = CompletableDeferred<Unit>()
        val provider = FakeProvider("p", listOf("popular", "latest", "comedy"), gates = mapOf("latest" to latest))
        val seen = mutableListOf<List<String>>()
        val collecting = async { sections(provider).collect { seen += ids(it) } }
        withTimeout(5_000) { while (listOf("popular") !in seen) delay(10) }
        assertEquals(listOf(emptyList(), listOf("popular")), seen)
        latest.complete(Unit)
        withTimeout(5_000) { collecting.await() }
        assertEquals(listOf("popular", "latest", "comedy"), seen.last())
    }

    @Test
    fun `a section that fails or is empty is left out and does not hold the others`() = runBlocking {
        val provider = FakeProvider("p", listOf("popular", "latest", "comedy", "drama"), failing = setOf("latest"), empty = setOf("comedy"))
        assertEquals(listOf("popular", "drama"), ids(sections(provider).last()))
    }

    @Test
    fun `only the popular list of an APK extension is a chart`() = runBlocking {
        assertEquals(listOf(true, false), sections(FakeProvider("apk:x", listOf("popular", "latest"))).last().map { it.ranked })
        assertEquals(listOf(false), sections(FakeProvider("native", listOf("popular"))).last().map { it.ranked })
    }
}
