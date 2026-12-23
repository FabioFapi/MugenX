package eu.kanade.tachiyomi.animesource

/** Extensions that publish several sources (one per language, mirrors…) create them here. */
interface AnimeSourceFactory {
    fun createSources(): List<AnimeSource>
}
