package eu.kanade.tachiyomi.animesource.model

/** A page of results. It used to be a data class: component functions and copy stay for old extensions. */
class AnimesPage(val animes: List<SAnime>, val hasNextPage: Boolean) {
    @Deprecated("AnimesPage is now a regular class")
    operator fun component1(): List<SAnime> = animes

    @Deprecated("AnimesPage is now a regular class")
    operator fun component2(): Boolean = hasNextPage

    @Deprecated("AnimesPage is now a regular class")
    fun copy(animes: List<SAnime> = this.animes, hasNextPage: Boolean = this.hasNextPage): AnimesPage =
        AnimesPage(animes, hasNextPage)
}
