package com.rix.mugenx.feature.home.components

import com.rix.mugenx.core.ui.component.withTitleArt
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import com.rix.mugenx.core.ui.component.heroHeight
import androidx.compose.foundation.shape.CircleShape
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.unit.min
import com.rix.mugenx.core.ui.platform.windowSizeDp
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.data.tmdb.TmdbImages
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.text.labelRes

/**
 * Featured title banner at the top of the Home.
 */

@Composable
internal fun HeroBanner(
    item: MediaItem,
    isSaved: Boolean,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    onToggleSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val art = item.withTitleArt()
    if (LocalIsDesktop.current || LocalIsTv.current) {
        DesktopHeroBanner(item, art, isSaved, onPlay, onInfo, onToggleSave, modifier)
        return
    }
    Box(
        modifier = modifier
            .padding(16.dp)
            .fillMaxWidth()
            .height(heroHeight(max = 460.dp))
            .clip(RoundedCornerShape(24.dp))
            .shimmer(RoundedCornerShape(24.dp)),
    ) {
        val imageUrl = art.backdropUrl ?: art.posterUrl
        if (imageUrl != null) {
            AppAsyncImage(
                model = imageUrl,
                contentDescription = art.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loadingShimmer = RectangleShape,
            )
        } else {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer))
        }
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        0.5f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.Black.copy(alpha = 0.92f),
                    ),
                ),
            ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = art.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(stringResource(item.type.labelRes()), art.year?.toString()).joinToString(" • ")
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Row(
                modifier = Modifier.padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledIconButton(onClick = onToggleSave, modifier = Modifier.focusHighlight(CircleShape, focusedScale = 1.1f)) {
                    Icon(
                        imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
                        contentDescription = stringResource(if (isSaved) Res.string.library_remove else Res.string.library_add),
                    )
                }
                Button(onClick = onPlay, modifier = Modifier.initialTvFocus().rememberTvFocus("hero/play").focusHighlight(CircleShape, focusedScale = 1.1f)) {
                    Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null)
                    Text(text = stringResource(Res.string.common_play), modifier = Modifier.padding(start = 8.dp))
                }
                FilledIconButton(onClick = onInfo, modifier = Modifier.rememberTvFocus("hero/info").focusHighlight(CircleShape, focusedScale = 1.1f)) {
                    Icon(imageVector = Icons.Filled.Info, contentDescription = stringResource(Res.string.common_info))
                }
            }
        }
    }
}

@Composable
private fun BoxScope.PosterBackdrop(posterUrl: String, title: String) {
    AppAsyncImage(
        model = posterUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().blur(40.dp).graphicsLayer { alpha = 0.7f },
    )
    AppAsyncImage(
        model = posterUrl,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(24.dp)
            .fillMaxHeight()
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(16.dp)),
        loadingShimmer = RectangleShape,
    )
}

private const val TMDB_BACKDROP_RATIO = 16f / 9f

@Composable
private fun DesktopHeroBanner(
    item: MediaItem,
    art: MediaItem,
    isSaved: Boolean,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    onToggleSave: () -> Unit,
    modifier: Modifier,
) {
    val page = MaterialTheme.colorScheme.background
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val imageHeight = maxWidth / TMDB_BACKDROP_RATIO
        val window = windowSizeDp().height
        val height = (if (window > 0.dp) min(imageHeight, window * DESKTOP_HERO_MAX_HEIGHT) else imageHeight).coerceAtLeast(1.dp)
        val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() }
        val wideUrl = art.backdropUrl?.takeIf { TmdbImages.isTmdb(it) }
        Box(modifier = Modifier.fillMaxWidth().height(height).clipToBounds().shimmer(RectangleShape)) {
            when {
                wideUrl != null -> AppAsyncImage(
                    model = TmdbImages.backdropFor(wideUrl, widthPx),
                    contentDescription = art.title,
                    contentScale = ContentScale.FillWidth,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxWidth().requiredHeight(imageHeight).align(Alignment.TopCenter),
                    loadingShimmer = RectangleShape,
                )
                art.posterUrl != null -> PosterBackdrop(posterUrl = art.posterUrl!!, title = art.title)
                else -> Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer))
            }
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0f to page.copy(alpha = 0.9f),
                        0.45f to page.copy(alpha = 0.35f),
                        0.7f to Color.Transparent,
                    ),
                ),
            )
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        1f to page,
                    ),
                ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(0.45f)
                    .padding(start = 48.dp, bottom = 40.dp),
            ) {
                Text(
                    text = art.title,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = listOfNotNull(stringResource(item.type.labelRes()), art.year?.toString()).joinToString(" • ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 8.dp),
                )
                Row(
                    modifier = Modifier.padding(top = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onPlay,
                        modifier = Modifier.initialTvFocus().rememberTvFocus("hero/play").focusHighlight(CircleShape, focusedScale = 1.05f),
                    ) {
                        Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null)
                        Text(text = stringResource(Res.string.common_play), modifier = Modifier.padding(start = 8.dp))
                    }
                    FilledIconButton(
                        onClick = onToggleSave,
                        modifier = Modifier.rememberTvFocus("hero/save").focusHighlight(CircleShape, focusedScale = 1.1f),
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
                            contentDescription = stringResource(if (isSaved) Res.string.library_remove else Res.string.library_add),
                        )
                    }
                    FilledIconButton(
                        onClick = onInfo,
                        modifier = Modifier.rememberTvFocus("hero/info").focusHighlight(CircleShape, focusedScale = 1.1f),
                    ) {
                        Icon(imageVector = Icons.Filled.Info, contentDescription = stringResource(Res.string.common_info))
                    }
                }
            }
        }
    }
}

private const val DESKTOP_HERO_MAX_HEIGHT = 0.7f
