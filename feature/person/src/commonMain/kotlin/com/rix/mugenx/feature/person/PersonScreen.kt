package com.rix.mugenx.feature.person

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.model.PersonCredit
import com.rix.mugenx.core.model.PersonRole
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.CreditCard
import com.rix.mugenx.core.ui.component.ErrorState
import com.rix.mugenx.core.ui.component.PersonPhoto
import com.rix.mugenx.core.ui.component.PosterGridPage
import com.rix.mugenx.core.ui.component.TitleSearchSheet
import com.rix.mugenx.core.ui.component.labelRes
import com.rix.mugenx.core.ui.component.posterGridCells
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.ui.state.SkeletonLayout
import com.rix.mugenx.core.ui.theme.MugenXTheme
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Page of a person: photo, a chip for every role they had and their titles, best known first. A
 * title is looked for in the sources only when it is chosen, see [TitleSearchSheet].
 */

private const val PlaceholderCount = 12

@Composable
fun PersonRoute(
    person: Person,
    onNavigateToDetails: (MediaItem) -> Unit,
    onSearchTitle: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PersonViewModel = koinViewModel(key = "person/${person.key}") { parametersOf(person) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PersonScreen(
        state = state,
        onSelectRole = viewModel::selectRole,
        onOpenCredit = viewModel::findTitle,
        onRetry = viewModel::load,
        onBack = onBack,
        modifier = modifier,
    )
    state.titleSearch?.let { search ->
        TitleSearchSheet(
            search = search,
            onOpen = {
                viewModel.closeTitleSearch()
                onNavigateToDetails(it)
            },
            onSearchByHand = {
                viewModel.closeTitleSearch()
                onSearchTitle(it)
            },
            onDismiss = viewModel::closeTitleSearch,
        )
    }
}

@Composable
internal fun PersonScreen(
    state: PersonUiState,
    onSelectRole: (PersonRole?) -> Unit,
    onOpenCredit: (PersonCredit) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PosterGridPage(title = state.person.name, onBack = onBack, modifier = modifier) {
        SkeletonLayout(
            state = state.credits,
            placeholder = { placeholderCredits },
            error = { message -> ErrorState(message = message, onRetry = onRetry) },
            modifier = Modifier.fillMaxSize(),
        ) { data ->
            val loaded = state.credits is LoadState.Success
            val credits = if (loaded) state.shownCredits else data
            LazyVerticalGrid(
                columns = posterGridCells(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    PersonHeader(state, onSelectRole)
                }
                items(credits, key = { it.key }, contentType = { "credit" }) { credit ->
                    val focus = if (credit === credits.first()) Modifier.initialTvFocus(ready = loaded) else Modifier
                    CreditCard(credit, onClick = { if (loaded) onOpenCredit(credit) }, modifier = focus)
                }
            }
        }
    }
}

@Composable
private fun PersonHeader(state: PersonUiState, onSelectRole: (PersonRole?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PersonPhoto(state.person, size = 96.dp)
            state.person.role?.let {
                Text(
                    text = stringResource(it.labelRes()),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.roles.size > 1) {
                item(key = "all") { RoleChip(stringResource(Res.string.common_all), state.role == null) { onSelectRole(null) } }
            }
            items(state.roles, key = { it.name }) { role ->
                RoleChip(stringResource(role.labelRes()), state.role == role) { onSelectRole(role) }
            }
        }
    }
}

@Composable
private fun RoleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null) }
        } else {
            null
        },
    )
}

private fun sampleCredit(index: Int, title: String, roles: Set<PersonRole>) = PersonCredit(
    titles = listOf(title),
    year = 2000 + index,
    type = MediaType.MOVIE,
    isMovie = true,
    isAnimation = false,
    posterUrl = null,
    score = 8.0,
    roles = roles,
    tmdbId = -index,
)

private val placeholderCredits = (1..PlaceholderCount).map { sampleCredit(it, "Titolo in caricamento", emptySet()) }

internal val previewPersonState = PersonUiState(
    person = Person("Nome Cognome", role = PersonRole.DIRECTING),
    credits = LoadState.Success(
        (1..9).map { sampleCredit(it, "Titolo $it", if (it % 3 == 0) setOf(PersonRole.WRITING) else setOf(PersonRole.DIRECTING)) },
    ),
    role = PersonRole.DIRECTING,
)

@Preview(showBackground = true)
@Composable
private fun PersonScreenPreview() {
    MugenXTheme { PersonScreen(previewPersonState, onSelectRole = {}, onOpenCredit = {}, onRetry = {}, onBack = {}) }
}
