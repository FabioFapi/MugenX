package com.rix.mugenx.feature.details.components

import androidx.compose.material3.AssistChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.rix.mugenx.core.data.metadata.CastMember
import com.rix.mugenx.core.model.PersonRole
import com.rix.mugenx.core.model.Person
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.anilist.AniListCharacter
import com.rix.mugenx.core.data.anilist.AniListStatus
import com.rix.mugenx.core.data.kitsu.KitsuStatus
import com.rix.mugenx.core.data.simkl.SimklStatus
import com.rix.mugenx.core.data.myanimelist.MyAnimeListStatus
import com.rix.mugenx.core.data.metadata.TitleExtras
import com.rix.mugenx.core.data.anilist.AniListCharacterRole
import com.rix.mugenx.core.data.anilist.AniListStaff
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.details_cast
import com.rix.mugenx.core.resources.details_created_by
import com.rix.mugenx.core.resources.details_directed_by
import androidx.compose.ui.text.font.FontStyle
import org.jetbrains.compose.resources.stringResource
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.ui.state.SkeletonLayout
import com.rix.mugenx.core.ui.state.dataOrNull
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.feature.details.AniListPanelState
import com.rix.mugenx.feature.details.KitsuPanelState
import com.rix.mugenx.feature.details.SimklPanelState
import com.rix.mugenx.feature.details.MyAnimeListPanelState
import com.rix.mugenx.feature.details.ReviewsState
import com.rix.mugenx.feature.details.TrackerPanelState

/**
 * Details body: playback messages, expandable synopsis and genres; then what others think and
 * what the user tracks — the rating and the "Your lists" card
 * with the AniList, MyAnimeList, Kitsu and Simkl entries — and finally who directed it and the characters row,
 * whose people open their own page. Reviews follow in
 * their own list item (ReviewsSection).
 */

@Composable
internal fun DetailsInfo(
    details: MediaDetails,
    characters: LoadState<List<AniListCharacter>>,
    aniListState: AniListPanelState,
    playbackMessage: UiText?,
    onSaveAniList: (status: AniListStatus?, progress: Int?, score: Double?) -> Unit,
    onRemoveFromAniList: () -> Unit,
    modifier: Modifier = Modifier,
    myAnimeListState: MyAnimeListPanelState = TrackerPanelState.Hidden,
    kitsuState: KitsuPanelState = TrackerPanelState.Hidden,
    simklState: SimklPanelState = TrackerPanelState.Hidden,
    onSaveMyAnimeList: (status: MyAnimeListStatus?, progress: Int?, score: Int?) -> Unit = { _, _, _ -> },
    onSaveKitsu: (status: KitsuStatus?, progress: Int?, score: Double?) -> Unit = { _, _, _ -> },
    onSaveSimkl: (status: SimklStatus?, progress: Int?, score: Int?) -> Unit = { _, _, _ -> },
    onRemoveFromMyAnimeList: () -> Unit = {},
    onRemoveFromKitsu: () -> Unit = {},
    onRemoveFromSimkl: () -> Unit = {},
    reviews: ReviewsState = ReviewsState.Hidden,
    onOpenUrl: (String) -> Unit = {},
    extras: TitleExtras? = null,
    directors: List<Person> = emptyList(),
    onOpenPerson: (Person) -> Unit = {},
    showRatings: Boolean = true,
    showSummary: Boolean = true,
    showExtras: Boolean = true,
) {
    val horizontal = Modifier.padding(horizontal = 16.dp)
    val textWidth = if (LocalIsTv.current) {
        Modifier.padding(horizontal = 8.dp).widthIn(max = TvTextMaxWidth)
    } else {
        horizontal.fillMaxWidth()
    }
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (showSummary) {
            playbackMessage?.let {
                Text(
                    text = it.asString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = horizontal.padding(bottom = 8.dp),
                )
            }
            extras?.tagline?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.titleSmall.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = horizontal.padding(bottom = 8.dp),
                )
            }
            details.synopsis?.takeIf { it.isNotBlank() }?.let {
                ExpandableSynopsis(text = it, modifier = textWidth)
            }
            if (details.genres.isNotEmpty()) {
                GenreBadges(
                    genres = details.genres,
                    modifier = horizontal.padding(top = 12.dp),
                )
            }
        }
        if (!showExtras) return@Column
        if (showRatings) {
            RatingsSummary(
                state = reviews,
                onOpenUrl = onOpenUrl,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
        TrackingPanel(
            aniList = aniListState,
            myAnimeList = myAnimeListState,
            kitsu = kitsuState,
            simkl = simklState,
            onSaveAniList = onSaveAniList,
            onRemoveFromAniList = onRemoveFromAniList,
            onSaveMyAnimeList = onSaveMyAnimeList,
            onSaveKitsu = onSaveKitsu,
            onSaveSimkl = onSaveSimkl,
            onRemoveFromMyAnimeList = onRemoveFromMyAnimeList,
            onRemoveFromKitsu = onRemoveFromKitsu,
            onRemoveFromSimkl = onRemoveFromSimkl,
            onOpenUrl = onOpenUrl,
            modifier = horizontal.padding(top = 16.dp),
        )
        if (directors.isNotEmpty()) {
            DirectorsLine(directors = directors, onOpenPerson = onOpenPerson, modifier = horizontal.padding(top = 24.dp))
        }
        if (characters is LoadState.Loading || characters.dataOrNull.orEmpty().isNotEmpty()) {
            SkeletonLayout(
                state = characters,
                placeholder = { placeholderCharacters },
                error = {},
                modifier = Modifier.padding(top = 24.dp),
            ) { list ->
                CharactersRow(characters = list, personOf = { it.voice() }, onOpenPerson = onOpenPerson)
            }
        } else if (!extras?.cast.isNullOrEmpty()) {
            val cast = extras.orEmptyCast()
            CharactersRow(
                characters = cast,
                title = stringResource(Res.string.details_cast),
                personOf = { shown -> extras?.cast?.getOrNull(-shown.id - 1)?.person() },
                onOpenPerson = onOpenPerson,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
    }
}

private val TvTextMaxWidth = 760.dp

private fun TitleExtras?.orEmptyCast(): List<AniListCharacter> =
    this?.cast.orEmpty().mapIndexed { index, member ->
        AniListCharacter(
            id = -(index + 1),
            name = member.name,
            imageUrl = member.photoUrl,
            role = AniListCharacterRole.SUPPORTING,
            voiceActor = member.character?.let { AniListStaff(-(index + 1), it, null) },
        )
    }

private fun AniListCharacter.voice(): Person? =
    voiceActor?.takeIf { it.id > 0 }?.let { Person(it.name, it.imageUrl, aniListId = it.id, role = PersonRole.VOICE) }

private fun CastMember.person(): Person? =
    tmdbId?.let { Person(name, photoUrl, tmdbId = it, role = PersonRole.ACTING) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DirectorsLine(directors: List<Person>, onOpenPerson: (Person) -> Unit, modifier: Modifier = Modifier) {
    val created = directors.first().role == PersonRole.CREATING
    Column(modifier = modifier) {
        Text(
            text = stringResource(if (created) Res.string.details_created_by else Res.string.details_directed_by),
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            directors.forEach { person ->
                AssistChip(onClick = { onOpenPerson(person) }, label = { Text(person.name) })
            }
        }
    }
}
