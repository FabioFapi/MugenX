package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.model.PersonCredit
import com.rix.mugenx.core.model.PersonRole
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import com.rix.mugenx.core.ui.text.labelRes
import com.rix.mugenx.core.ui.theme.MugenXTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A person in a row (photo in their [avatarShape], name and what they do) and one of their titles as a poster
 * card, shared by the search and by the page of the person.
 */

private val PersonPhotoSize = 88.dp

@Composable
fun PersonPhoto(person: Person, size: Dp, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size).clip(avatarShape(person.name)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        val url = person.photoUrl
        if (url == null) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.45f),
            )
        } else {
            AppAsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loadingShimmer = RectangleShape,
            )
        }
    }
}

@Composable
fun PersonCard(person: Person, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = avatarShape(person.name)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(PersonPhotoSize + 12.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .rememberTvFocus("person/${person.key}")
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    ) {
        PersonPhoto(
            person = person,
            size = PersonPhotoSize,
            modifier = Modifier
                .focusHighlight(focused = focused, shape = shape)
                .clip(shape)
                .indication(interactionSource, ripple(focusRingShape = shape)),
        )
        Text(
            text = person.name,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        person.role?.let {
            Text(
                text = stringResource(it.labelRes()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun CreditCard(credit: PersonCredit, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp? = null) {
    MediaCard(
        title = credit.title,
        posterUrl = credit.posterUrl,
        width = width,
        onClick = onClick,
        typeLabel = stringResource(credit.type.labelRes()),
        score = credit.displayScore(),
        year = credit.year,
        focusKey = "credit/${credit.key}",
        modifier = modifier,
    )
}

@Composable
private fun PersonCredit.displayScore(): Double? =
    if (type == MediaType.ANIME) MediaItem("credit/$key", "", type, title, posterUrl, null, year).displayScore(score) else score

fun PersonRole.labelRes(): StringResource = when (this) {
    PersonRole.DIRECTING -> Res.string.person_role_directing
    PersonRole.CREATING -> Res.string.person_role_creating
    PersonRole.ACTING -> Res.string.person_role_acting
    PersonRole.VOICE -> Res.string.person_role_voice
    PersonRole.WRITING -> Res.string.person_role_writing
    PersonRole.OTHER -> Res.string.person_role_other
}

@Preview(showBackground = true)
@Composable
private fun PersonCardPreview() {
    MugenXTheme { PersonCard(Person("Nome Cognome", role = PersonRole.DIRECTING), onClick = {}) }
}
