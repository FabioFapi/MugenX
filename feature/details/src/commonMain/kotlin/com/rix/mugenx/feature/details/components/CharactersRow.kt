package com.rix.mugenx.feature.details.components

import androidx.compose.runtime.getValue
import androidx.compose.material3.ripple
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.indication
import androidx.compose.foundation.clickable
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.model.Person
import androidx.compose.ui.graphics.RectangleShape
import com.rix.mugenx.core.ui.modifier.HorizontalShelf
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import com.rix.mugenx.core.ui.modifier.mouseDragScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.component.avatarShape
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.data.anilist.AniListCharacter
import com.rix.mugenx.core.data.anilist.AniListCharacterRole
import com.rix.mugenx.core.data.anilist.AniListStaff
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.theme.MugenXTheme

/**
 * Horizontal row of AniList characters with avatar, name, role and Japanese voice actor;
 * cards share the same text line count so they stay aligned.
 */

private val AvatarSize = 96.dp
private val CardWidth = AvatarSize + 8.dp
private const val NameMaxLines = 2

private data class CardTextLines(val name: Int, val voiceActor: Int)

@Composable
private fun rememberCardTextLines(characters: List<AniListCharacter>, nameStyle: TextStyle): CardTextLines {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val widthPx = with(density) { CardWidth.roundToPx() }
    return remember(characters, nameStyle, density, widthPx) {
        val nameLines = characters.maxOfOrNull { character ->
            measurer.measure(
                text = character.name,
                style = nameStyle,
                maxLines = NameMaxLines,
                constraints = Constraints(maxWidth = widthPx),
            ).lineCount
        } ?: 1
        CardTextLines(
            name = nameLines.coerceIn(1, NameMaxLines),
            voiceActor = if (characters.any { it.voiceActor != null }) 1 else 0,
        )
    }
}

@Composable
internal fun CharactersRow(
    characters: List<AniListCharacter>,
    modifier: Modifier = Modifier,
    title: String? = null,
    personOf: (AniListCharacter) -> Person? = { null },
    onOpenPerson: (Person) -> Unit = {},
) {
    val nameStyle = MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center)
    val lines = rememberCardTextLines(characters, nameStyle)
    Column(modifier = modifier) {
        Text(
            text = title ?: stringResource(Res.string.details_characters),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp).shimmer(ShimmerTextShape),
        )
        val rowState = rememberLazyListState()
        HorizontalShelf(state = rowState, modifier = Modifier.padding(top = 12.dp)) {
            LazyRow(
                state = rowState,
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.focusRestorer().mouseDragScroll(rowState),
            ) {
                items(characters, key = { it.id }) { character ->
                    val person = personOf(character)
                    CharacterCard(character, lines, nameStyle, onClick = person?.let { { onOpenPerson(it) } })
                }
            }
        }
    }
}

@Composable
private fun CharacterCard(character: AniListCharacter, lines: CardTextLines, nameStyle: TextStyle, onClick: (() -> Unit)?) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = avatarShape(character.name)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(CardWidth).then(
            if (onClick == null) {
                Modifier
            } else {
                Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            },
        ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(AvatarSize)
                .focusHighlight(focused = focused, shape = shape)
                .clip(shape)
                .indication(interactionSource, ripple(focusRingShape = shape))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .shimmer(shape),
        ) {
            if (character.imageUrl == null) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(40.dp),
                )
            } else {
                AppAsyncImage(
                    model = character.imageUrl,
                    contentDescription = character.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(AvatarSize),
                    loadingShimmer = RectangleShape,
                )
            }
        }
        Text(
            text = character.name,
            style = nameStyle,
            minLines = lines.name,
            maxLines = NameMaxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp).shimmer(ShimmerTextShape),
        )
        if (lines.voiceActor > 0) {
            Text(
                text = character.voiceActor?.name.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                minLines = lines.voiceActor,
                maxLines = lines.voiceActor,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp).shimmer(ShimmerTextShape),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CharactersRowPreview() {
    MugenXTheme {
        CharactersRow(
            characters = listOf(
                AniListCharacter(1, "Edward Elric \"Fullmetal Alchemist\"", null, AniListCharacterRole.MAIN, AniListStaff(1, "Romi Park", null)),
                AniListCharacter(2, "Alphonse Elric", null, AniListCharacterRole.MAIN, AniListStaff(2, "Rie Kugimiya", null)),
                AniListCharacter(3, "Roy Mustang", null, AniListCharacterRole.SUPPORTING, AniListStaff(3, "Shinichiro Miki", null)),
                AniListCharacter(4, "Winry Rockbell", null, AniListCharacterRole.SUPPORTING, null),
            ),
            modifier = Modifier.padding(vertical = 16.dp),
        )
    }
}
