package com.rix.mugenx.feature.search

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.rix.mugenx.core.data.SearchableProvider
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.SearchResultsViewOption
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.feature.search.components.SearchActions

/**
 * Previews of the search screen in its main states: idle, suggestions, results by provider,
 * results grid and loading.
 */

private fun sample(provider: String, n: Int, title: String, type: MediaType = MediaType.MOVIE) = MediaItem(
    id = "$provider-$n",
    sourceProviderId = provider,
    type = type,
    title = title,
    posterUrl = null,
    backdropUrl = null,
    year = 2000 + n,
    score = 6.0 + n / 10.0,
)

private val Providers = listOf(SearchableProvider("alpha", "Alpha"), SearchableProvider("beta", "Beta"))

private val AlphaResults = ProviderResults(
    providerId = "alpha",
    providerName = "Alpha",
    status = ProviderStatus.Loaded,
    pages = listOf((1..6).map { sample("alpha", it, if (it == 1) "Matrix" else "Matrix $it") }),
    hasMore = true,
)

private val BetaResults = ProviderResults(
    providerId = "beta",
    providerName = "Beta",
    status = ProviderStatus.Loaded,
    pages = listOf((1..4).map { sample("beta", it, "The Matrix Anime $it", MediaType.ANIME) }),
)

private val ResultsState = SearchUiState(
    query = "matrix",
    run = RunningSearch("matrix", SubmitOrigin.FIELD, serial = 1, fetching = false),
    providers = listOf(AlphaResults, BetaResults),
    searchableProviders = Providers,
)

@Composable
private fun SearchPreview(state: SearchUiState) {
    MugenXTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            SearchContent(state = state, actions = SearchActions.Preview, field = rememberTextFieldState(state.query))
        }
    }
}

@Preview(name = "Idle", showBackground = true)
@Composable
private fun IdlePreview() = SearchPreview(
    SearchUiState(
        history = listOf("matrix", "inception", "one piece"),
        recentItems = listOf(sample("alpha", 1, "Matrix"), sample("beta", 2, "Cowboy Bebop", MediaType.ANIME)),
    ),
)

@Preview(name = "Suggestions", showBackground = true)
@Composable
private fun SuggestionsPreview() = SearchPreview(
    SearchUiState(
        query = "mat",
        suggestions = SearchSuggestions(
            query = "mat",
            texts = listOf("matrix", "Matrix Reloaded", "Matilda"),
            items = AlphaResults.items.take(3),
        ),
        suggesting = true,
    ),
)

@Preview(name = "Results – by source", showBackground = true)
@Composable
private fun ResultsByProviderPreview() = SearchPreview(ResultsState)

@Preview(name = "Results – grid (tablet)", showBackground = true, device = Devices.TABLET)
@Composable
private fun ResultsGridPreview() = SearchPreview(
    ResultsState.copy(filters = SearchFilters(view = SearchResultsViewOption.GRID)),
)

@Preview(name = "Loading", showBackground = true)
@Composable
private fun LoadingPreview() = SearchPreview(
    ResultsState.copy(
        run = RunningSearch("matrix", SubmitOrigin.FIELD, serial = 1, fetching = true),
        providers = listOf(ProviderResults("alpha", "Alpha"), ProviderResults("beta", "Beta")),
    ),
)

@Preview(name = "Empty", showBackground = true)
@Composable
private fun EmptyPreview() = SearchPreview(
    ResultsState.copy(
        query = "zzzz",
        providers = listOf(AlphaResults.copy(pages = listOf(emptyList()), hasMore = false)),
    ),
)

@Preview(name = "Error", showBackground = true)
@Composable
private fun ErrorPreview() = SearchPreview(
    ResultsState.copy(
        providers = listOf(
            ProviderResults("alpha", "Alpha", ProviderStatus.Failed(UiText.Res(Res.string.error_network))),
            ProviderResults("beta", "Beta", ProviderStatus.Failed(UiText.Res(Res.string.error_network))),
        ),
    ),
)

@Preview(name = "Partial error", showBackground = true)
@Composable
private fun PartialErrorPreview() = SearchPreview(
    ResultsState.copy(
        providers = listOf(
            AlphaResults.copy(nextPageError = true),
            ProviderResults("beta", "Beta", ProviderStatus.Failed(UiText.Res(Res.string.search_provider_failed))),
        ),
    ),
)
