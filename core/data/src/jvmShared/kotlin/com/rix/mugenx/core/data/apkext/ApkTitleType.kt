package com.rix.mugenx.core.data.apkext

import com.rix.mugenx.core.model.MediaType

/**
 * Film, series or anime: APK extensions have no field for it, so it is read from the clues they
 * leave, in this order: a source that names itself after anime only has anime; an animation genre
 * is anime, because those titles need the anime services; then the folder of the title's address
 * ("/movie/…", "/tv/…"); then the name of the source, when a site is split in two ("Site (Movie)").
 * Without a clear clue a title stays anime, what these extensions are made for: "series" folders
 * are not one, since many anime sites have them. The title page then corrects the type with TMDB.
 */
internal fun titleType(sourceName: String, url: String, genres: List<String>): MediaType {
    if (ANIME_SOURCE.containsMatchIn(sourceName)) return MediaType.ANIME
    if (genres.any { ANIMATION_GENRE.containsMatchIn(it) }) return MediaType.ANIME
    val folders = url.substringBefore('?').substringBefore('#').substringAfter("://").lowercase().split('/').dropLast(1)
    return folders.firstNotNullOfOrNull { folder ->
        when (folder) {
            in ANIME_FOLDERS -> MediaType.ANIME
            in MOVIE_FOLDERS -> MediaType.MOVIE
            in TV_FOLDERS -> MediaType.TV_SHOW
            else -> null
        }
    } ?: when (SOURCE_PART.find(sourceName)?.groupValues?.get(1)?.lowercase()) {
        null -> MediaType.ANIME
        in MOVIE_FOLDERS -> MediaType.MOVIE
        else -> MediaType.TV_SHOW
    }
}

private val ANIME_SOURCE = Regex("""\bani|anime|donghua|hentai""", RegexOption.IGNORE_CASE)
private val ANIMATION_GENRE = Regex("""\banim|cartoon|donghua""", RegexOption.IGNORE_CASE)
private val ANIME_FOLDERS = setOf("anime", "animes", "donghua")
private val MOVIE_FOLDERS = setOf("movie", "movies", "film", "films")
private val TV_FOLDERS = setOf("tv", "tv-show", "tv-shows", "tvshow", "tvshows")
private val SOURCE_PART = Regex("""\((movies?|films?|tv|tv shows?|series)\)""", RegexOption.IGNORE_CASE)
