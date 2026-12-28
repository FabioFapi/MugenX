package com.rix.mugenx

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.data.PluginLoader
import com.rix.mugenx.core.data.share.SharedTitleRequests
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.ProviderCapability
import com.rix.mugenx.core.providerapi.ProviderMetadata
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNull
import kotlinx.coroutines.flow.MutableStateFlow
import okio.Path.Companion.toOkioPath
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/**
 * A shared link opened in the whole app: the title is found in the sources and its page opens, at
 * once when one source has it, after a choice when more do. With SHARE_SHOTS set to a folder, the
 * screens are also saved there as pictures.
 */
@OptIn(ExperimentalTestApi::class)
class SharedTitleTest {
    private val root = Files.createTempDirectory("share").toFile()

    private class Source(id: String, private val titles: List<String>) : ContentProvider {
        override val metadata = ProviderMetadata(id, id, setOf(ProviderCapability.METADATA_SEARCH, ProviderCapability.DETAILS), apiVersion = 6)
        override suspend fun search(query: SearchQuery) = PagedResult(
            titles.filter { query.text.lowercase() in it.lowercase() }.map { MediaItem("$it-id", metadata.id, MediaType.MOVIE, it, null, null, 1980) }, 1, false,
        )
        override suspend fun loadDetails(item: MediaItem) = MediaDetails(item, "Plot from ${metadata.id}", emptyList(), emptyList())
        override suspend fun loadLinks(item: MediaItem): List<PlaybackSource> = emptyList()
    }

    @AfterTest
    fun close() {
        stopKoin()
        root.deleteRecursively()
    }

    private fun open(name: String, vararg sources: Source, choose: String? = null, expected: String) {
        Locale.setDefault(Locale.ITALIAN)
        val koin = startKoin {
            modules(
                appModules(UpdateConfig("", 1, "1", false), WatchPartyConfig("")) +
                    module { single { AppPaths(root.toOkioPath(), File(root, "cache").toOkioPath(), File(root, "downloads").toOkioPath()) } },
            )
        }.koin
        @Suppress("UNCHECKED_CAST")
        val loaded = PluginLoader::class.java.getDeclaredField("_loadedProviders").apply { isAccessible = true }
            .get(koin.get<PluginLoader>()) as MutableStateFlow<List<ContentProvider>>
        loaded.value = sources.toList()
        val requests = koin.get<SharedTitleRequests>()
        runDesktopComposeUiTest(width = 900, height = 700) {
            requests.handle("mugenx://title?t=Example%20Heroes&y=1980&k=movie")
            setContent { CompositionLocalProvider(LocalIsDesktop provides true) { MugenXRoot(onExit = {}) } }
            fun shot(step: String) = System.getenv("SHARE_SHOTS")?.let { dir ->
                val picture = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
                File(dir, "share_${name}_$step.png").writeBytes(picture.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
            if (choose != null) {
                waitUntilAtLeastOneExists(hasText(choose), 15_000)
                onAllNodesWithText(choose).onFirst().performClick()
            }
            waitUntilAtLeastOneExists(hasText(expected), 20_000)
            shot("page")
            assertNull(requests.pending.value)
        }
    }

    @Test
    fun theOnlySourceThatHasItOpensAtOnce() =
        open("one", Source("one", listOf("Example Heroes")), Source("two", listOf("Another")), expected = "Plot from one")

    @Test
    fun withMoreSourcesTheUserChooses() =
        open("two", Source("one", listOf("Example Heroes")), Source("two", listOf("Example Heroes")), choose = "two", expected = "Plot from two")
}
