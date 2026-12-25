package com.rix.mugenx.core.data.people

import com.rix.mugenx.core.data.ProviderSearchResult
import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.apkext.DesktopApkExtensionLoader
import com.rix.mugenx.core.data.apkext.apkProviders
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.model.PersonCredit
import com.rix.mugenx.core.model.PersonRole
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.KeyValueStorage
import com.rix.mugenx.core.providerapi.ProviderContext
import com.rix.mugenx.core.providerapi.ProviderLogger
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.net.URLClassLoader
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Real searches of people and filmographies. Runs only with TMDB_API_KEY set:
 * `TMDB_API_KEY=… ./gradlew :core:data:desktopTest --tests '*PeopleLiveTest*'`. With
 * APK_EXTENSION set to an APK file, or PLUGIN_JAR and PLUGIN_CLASSES (separated by commas) to a JVM
 * plugin, it also looks for the titles of the people in PEOPLE (separated by commas) there.
 */
class PeopleLiveTest {
    private val key = System.getenv("TMDB_API_KEY").orEmpty()
    private val json = Json { ignoreUnknownKeys = true }
    private val client = HttpClient(OkHttp) { expectSuccess = false }
    private val tmdb = TmdbApi(client, json, TmdbConfig(key))
    private val people = PeopleRepository(tmdb, AniListApi(client, json))

    @Test
    fun directorsActorsAndTitles() = runBlocking {
        if (key.isBlank()) return@runBlocking
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("it-IT"))
        try {
            for (query in listOf("hayao miyazaki", "nolan", "matrix", "one piece", "leonardo dicaprio", "megumi hayashibara")) {
                val found = people.search(query)
                println("$query -> ${found.map { "${it.name}/${it.role}/${it.tmdbId}/${it.aniListId}" }}")
            }
            val miyazaki = people.search("hayao miyazaki").first()
            val directed = people.credits(miyazaki).filter { PersonRole.DIRECTING in it.roles }
            println("${directed.size}: " + directed.joinToString { "${it.title} (${it.year}) ${it.tmdbId}/${it.aniListId}" })
            assertTrue(directed.take(15).any { 2001 == it.year && it.tmdbId == 129 && it.aniListId == 199 })
            assertEquals(directed.size, directed.distinctBy { it.key }.size)
            assertEquals(emptyList(), people.search("one piece"))
            assertEquals(emptyList(), people.search("matrix"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun titlesInSources() = runBlocking {
        val sources = sources()
        if (key.isBlank() || sources.isEmpty()) return@runBlocking
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("it-IT"))
        try {
            for (name in (env("PEOPLE") ?: "vince gilligan,makoto shinkai").split(',')) {
                val person = people.search(name).firstOrNull() ?: error(name)
                val credits = people.credits(person).filter { person.role in it.roles }.take(TITLES_PER_PERSON)
                println("$name = ${person.name}/${person.tmdbId}/${person.aniListId}")
                val found = coroutineScope {
                    sources.mapValues { (_, source) -> async { credits.map { find(it, source) } } }.mapValues { it.value.await() }
                }
                for ((id, lines) in found) {
                    println("== $name in $id: ${lines.count { it.second }}/${credits.size}")
                    lines.forEach { println("   ${it.first}") }
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private suspend fun find(credit: PersonCredit, source: ContentProvider): Pair<String, Boolean> {
        val answers = mutableListOf<String>()
        val found = findTitle(credit, { setOf("s") }, { withOtherNames(tmdb, it) }) { title, _ ->
            flow {
                val result = runCatching { source.search(SearchQuery(title)) }
                answers += "$title=" + result.fold({ page -> page.items.take(5).map { "${it.title}/${it.year}/${it.type}" }.toString() }, { it.toString() })
                emit(ProviderSearchResult("s", "s", result))
            }
        }.last()
        val name = "${credit.title} (${credit.year}, ${credit.type})"
        val matches = found.matches.map { "${it.item.title}/${it.item.year}/${it.item.type}" }
        return if (matches.isEmpty()) "MISS $name $answers" to false else "$name -> $matches" to true
    }

    private fun sources(): Map<String, ContentProvider> {
        val work = Files.createTempDirectory("people-live").toFile()
        val native = env("PLUGIN_JAR")?.let { jar ->
            val loader = URLClassLoader(arrayOf(File(jar).toURI().toURL()), javaClass.classLoader)
            env("PLUGIN_CLASSES").orEmpty().split(',').map { loader.loadClass(it).getDeclaredConstructor().newInstance() as ContentProvider }
        }
        val apk = env("APK_EXTENSION")?.let(::File)?.let { file ->
            val loaded = DesktopApkExtensionLoader(OkHttpClient(), "test", File(work, "data")).load(file.copyTo(File(work, file.name)))
            apkProviders(loaded, loaded.packageName).take(1)
        }
        return (native.orEmpty() + apk.orEmpty()).onEach { it.attach(TestContext(work)) }.associateBy { it.metadata.id }
    }

    private fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

    private class TestContext(work: File) : ProviderContext {
        override val storage = object : KeyValueStorage {
            private val map = HashMap<String, String>()
            override fun getString(key: String): String? = map[key]
            override fun putString(key: String, value: String?) {
                if (value == null) map.remove(key) else map[key] = value
            }
            override fun keys(): Set<String> = map.keys
        }
        override val cacheDir = File(work, "cache").apply { mkdirs() }
        override val httpClient = OkHttpClient()
        override val logger = object : ProviderLogger {
            override fun debug(message: String) = Unit
            override fun warn(message: String, error: Throwable?) = println("WARN $message $error")
        }
        override val appVersion = "test"
    }

    private companion object {
        const val TITLES_PER_PERSON = 8
    }
}
