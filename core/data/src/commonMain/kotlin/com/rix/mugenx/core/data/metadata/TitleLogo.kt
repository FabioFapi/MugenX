package com.rix.mugenx.core.data.metadata

import com.rix.mugenx.core.data.tmdb.TmdbImages
import com.rix.mugenx.core.data.tmdb.TmdbLogoDto

/**
 * The logo a title shows over its background. TMDB keeps one per language: the app's language
 * comes first, then the title's original one (the logo the studio made), English, and last the
 * ones with no text. Other languages are left out: a logo is read, not just looked at.
 */
internal object TitleLogo {

    fun pick(logos: List<TmdbLogoDto>, language: String, originalLanguage: String?): String? {
        val app = language.substringBefore('-').lowercase()
        val original = originalLanguage?.lowercase()
        fun rank(logo: TmdbLogoDto): Int? {
            val own = logo.language?.lowercase()
            return when {
                own == null || own.isEmpty() -> 3
                own == app -> 0
                own == original -> 1
                own == "en" -> 2
                else -> null
            }
        }
        return logos
            .filter { it.filePath.isNotBlank() && !it.filePath.endsWith(".svg", ignoreCase = true) }
            .mapNotNull { logo -> rank(logo)?.let { logo to it } }
            .sortedWith(
                compareBy<Pair<TmdbLogoDto, Int>> { it.second }
                    .thenByDescending { it.first.voteAverage }
                    .thenByDescending { it.first.voteCount }
                    .thenByDescending { it.first.width },
            )
            .firstOrNull()
            ?.let { TmdbImages.logo(it.first.filePath) }
    }
}
