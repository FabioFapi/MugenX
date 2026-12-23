package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.metadata.TitleExtras
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.ProvideTvPageScroll
import org.jetbrains.compose.resources.stringResource

/**
 * "More info" page of the TV details: the title, the options that were in the phone's top bar
 * (change the TMDB match; there is no sharing from a television), the whole synopsis and the genres, then [content]: ratings,
 * the user's lists, the cast and the reviews. The focus starts on the first option; Down walks
 * through the rest, and the page scrolls only when what gets the focus is out of view.
 */

private val LogoHeight = 72.dp
private val LogoMaxWidth = 320.dp

private val TextMaxWidth = 760.dp

private val ContentMargin = 16.dp

@Composable
internal fun TvInfoPage(
    title: String,
    logoUrl: String?,
    details: MediaDetails,
    modifier: Modifier = Modifier,
    extras: TitleExtras? = null,
    onChangeMatch: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.requestFocusWhenReady() }
    ProvideTvPageScroll {
        LazyColumn(
            contentPadding = PaddingValues(start = TvPageStart - ContentMargin, end = 32.dp, top = TvPageTop, bottom = 40.dp),
            modifier = modifier.fillMaxSize(),
        ) {
            item(key = "header", contentType = "header") {
                Column(modifier = Modifier.padding(horizontal = ContentMargin)) {
                    if (logoUrl != null) {
                        TitleLogo(logoUrl, height = LogoHeight, maxWidth = LogoMaxWidth, modifier = Modifier.tvEntrance(0))
                    } else {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.tvEntrance(0),
                        )
                    }
                    if (onChangeMatch != null) {
                        TvMenuEntry(
                            label = stringResource(Res.string.tmdb_match_change),
                            icon = Icons.Rounded.Sync,
                            onClick = onChangeMatch,
                            modifier = Modifier.padding(top = 16.dp).tvEntrance(1).focusRequester(firstFocus),
                        )
                    }
                }
            }
            item(key = "summary", contentType = "info") {
                Column(modifier = Modifier.padding(horizontal = ContentMargin, vertical = 16.dp).tvEntrance(2)) {
                    extras?.tagline?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.titleMedium.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp).widthIn(max = TextMaxWidth),
                        )
                    }
                    details.synopsis?.takeIf { it.isNotBlank() }?.let {
                        Text(text = it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.widthIn(max = TextMaxWidth))
                    }
                    if (details.genres.isNotEmpty()) {
                        GenreBadges(genres = details.genres, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
            item(key = "content", contentType = "info") {
                val start = if (onChangeMatch == null) Modifier.focusRequester(firstFocus).focusGroup() else Modifier
                Column(modifier = start.tvEntrance(3)) { content() }
            }
        }
    }
}
