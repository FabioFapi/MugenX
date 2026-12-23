package com.rix.mugenx.feature.details.components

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
import com.rix.mugenx.core.data.myanimelist.MyAnimeListStatus
import com.rix.mugenx.core.data.metadata.TitleExtras
import com.rix.mugenx.core.data.anilist.AniListCharacterRole
import com.rix.mugenx.core.data.anilist.AniListStaff
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.details_cast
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
import com.rix.mugenx.feature.details.MyAnimeListPanelState
import com.rix.mugenx.feature.details.ReviewsState
import com.rix.mugenx.feature.details.TrackerPanelState

/**
 * Details body: playback messages, expandable synopsis and genres; then what others think and
 * what the user tracks — the rating (mean of AniList and MyAnimeList) and the "Your lists" card
 * with the AniList and MyAnimeList entries — and finally the characters row. Reviews follow in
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
    onSaveMyAnimeList: (status: MyAnimeListStatus?, progress: Int?, score: Int?) -> Unit = { _, _, _ -> },
    onRemoveFromMyAnimeList: () -> Unit = {},
    reviews: ReviewsState = ReviewsState.Hidden,
    onOpenUrl: (String) -> Unit = {},
    extras: TitleExtras? = null,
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
            onSaveAniList = onSaveAniList,
            onRemoveFromAniList = onRemoveFromAniList,
            onSaveMyAnimeList = onSaveMyAnimeList,
            onRemoveFromMyAnimeList = onRemoveFromMyAnimeList,
            modifier = horizontal.padding(top = 16.dp),
        )
        if (characters is LoadState.Loading || characters.dataOrNull.orEmpty().isNotEmpty()) {
            SkeletonLayout(
                state = characters,
                placeholder = { placeholderCharacters },
                error = {},
                modifier = Modifier.padding(top = 24.dp),
            ) { list ->
                CharactersRow(characters = list)
            }
        } else if (!extras?.cast.isNullOrEmpty()) {
            val cast = extras.orEmptyCast()
            CharactersRow(
                characters = cast,
                title = stringResource(Res.string.details_cast),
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
