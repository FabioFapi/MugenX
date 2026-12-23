package com.rix.mugenx.feature.details.components

import com.rix.mugenx.core.data.anilist.AniListCharacter
import com.rix.mugenx.core.data.anilist.AniListCharacterRole
import com.rix.mugenx.core.data.anilist.AniListStaff
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Season

/**
 * Placeholder data for the details skeleton: the real title and images from navigation,
 * invented details and characters for the rest.
 */

private const val PlaceholderEpisodes = 12
private const val PlaceholderCharacters = 6
private const val PlaceholderRecommendations = 8

private const val PlaceholderEpisodeTitle = "Titolo dell'episodio"
private val PlaceholderTitleLengths = listOf(16, 11, 14, 9, 13, 16)

internal fun placeholderDetails(item: MediaItem): MediaDetails = MediaDetails(
    item = item,
    synopsis = "Trama del titolo in caricamento, lunga abbastanza da occupare le righe della scheda " +
        "ridotta come farà quella vera una volta arrivata dal provider. ".repeat(4),
    genres = listOf("Azione", "Avventura", "Fantasy"),
    cast = emptyList(),
    status = "In corso",
    score = 8.0,
    recommendations = (1..PlaceholderRecommendations).map { n ->
        item.copy(
            id = "placeholder-recommendation-$n",
            title = "Titolo consigliato",
            posterUrl = null,
            backdropUrl = null,
            year = null,
            badges = emptyList(),
            score = null,
        )
    },
    seasons = if (item.type == MediaType.MOVIE) emptyList() else listOf(
        Season(
            number = 1,
            episodes = (1..PlaceholderEpisodes).map { n ->
                Episode(
                    item = item.copy(id = "placeholder-episode-$n"),
                    seasonNumber = 1,
                    episodeNumber = n,
                    title = PlaceholderEpisodeTitle.take(PlaceholderTitleLengths[n % PlaceholderTitleLengths.size]),
                )
            },
        ),
    ),
)

internal val placeholderCharacters: List<AniListCharacter> = (1..PlaceholderCharacters).map { n ->
    AniListCharacter(
        id = -n,
        name = "Personaggio",
        imageUrl = null,
        role = AniListCharacterRole.MAIN,
        voiceActor = AniListStaff(id = -n, name = "Doppiatore", imageUrl = null),
    )
}
