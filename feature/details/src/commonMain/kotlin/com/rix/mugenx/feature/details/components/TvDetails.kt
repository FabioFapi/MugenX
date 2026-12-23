package com.rix.mugenx.feature.details.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.tmdb.TmdbImages
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import kotlinx.coroutines.delay

/**
 * TV details, laid out like the big streaming apps on a television: the title's picture behind
 * the whole screen and, over it, one page at a time.
 * - [TvDetailsPage.Title]: logo, badges, synopsis and a vertical menu (TvTitlePage).
 * - [TvDetailsPage.Episodes]: seasons or versions on the left, their episodes on the right.
 * - [TvDetailsPage.MoreLikeThis]: the recommended titles in a grid.
 * - [TvDetailsPage.Info]: ratings, tracking, cast, reviews and the title's options.
 * Back goes from a page to the title page, and from there out of the screen.
 *
 * Nothing stands still: the picture drifts slowly, the title page comes in piece by piece, the
 * pages slide over each other while the picture steps back behind a veil, and the menu entry
 * under the remote grows into a pill. Spatial motion and fades come from the theme's motion
 * scheme; only the picture's drift, too slow for any of its specs, has its own timing.
 */

internal enum class TvDetailsPage { Title, Episodes, MoreLikeThis, Info }

private const val DriftMillis = 24_000

private const val DriftZoom = 1.08f

private const val EntranceStepMillis = 45L

private val EntranceRise = 24.dp

@Composable
internal fun TvDetails(
    page: TvDetailsPage,
    onPageChange: (TvDetailsPage) -> Unit,
    imageUrl: String?,
    modifier: Modifier = Modifier,
    content: @Composable (page: TvDetailsPage, returnedFrom: TvDetailsPage?) -> Unit,
) {
    var returnedFrom by remember { mutableStateOf<TvDetailsPage?>(null) }
    PlatformBackHandler(enabled = page != TvDetailsPage.Title) {
        returnedFrom = page
        onPageChange(TvDetailsPage.Title)
    }
    val motion = MaterialTheme.motionScheme
    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        TvBackdrop(imageUrl = imageUrl, dimmed = page != TvDetailsPage.Title)
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState != TvDetailsPage.Title
                val spatial = motion.defaultSpatialSpec<IntOffset>()
                val enter = slideInHorizontally(spatial) { width -> if (forward) width / 6 else -width / 6 } +
                    fadeIn(motion.defaultEffectsSpec())
                val exit = slideOutHorizontally(spatial) { width -> if (forward) -width / 6 else width / 6 } +
                    fadeOut(motion.fastEffectsSpec())
                enter togetherWith exit
            },
            label = "tvDetailsPage",
            modifier = Modifier.fillMaxSize(),
        ) { shown ->
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                content(shown, returnedFrom)
            }
        }
    }
}

@Composable
private fun TvBackdrop(imageUrl: String?, dimmed: Boolean, modifier: Modifier = Modifier) {
    val surface = MaterialTheme.colorScheme.surface
    val motion = MaterialTheme.motionScheme
    val veil by animateFloatAsState(if (dimmed) 1f else 0f, motion.slowEffectsSpec(), label = "backdropVeil")
    val drift = rememberInfiniteTransition(label = "backdropDrift")
    val zoom by drift.animateFloat(
        initialValue = 1f,
        targetValue = DriftZoom,
        animationSpec = infiniteRepeatable(tween(DriftMillis, easing = LinearEasing), RepeatMode.Reverse),
        label = "backdropZoom",
    )
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val width = with(LocalDensity.current) { maxWidth.roundToPx() }
        val sharpUrl = imageUrl?.let { TmdbImages.backdropFor(it, width) }
        Crossfade(targetState = sharpUrl, animationSpec = motion.slowEffectsSpec(), label = "backdrop") { url ->
            if (url != null) {
                AppAsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopEnd,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        transformOrigin = TransformOrigin(0.75f, 0.25f)
                    },
                )
            }
        }
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to surface,
                    0.32f to surface.copy(alpha = 0.86f),
                    0.62f to surface.copy(alpha = 0.25f),
                    0.85f to Color.Transparent,
                ),
            ),
        )
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.55f to Color.Transparent, 1f to surface),
            ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = veil }
                .background(surface.copy(alpha = 0.8f)),
        )
    }
}

@Composable
internal fun Modifier.tvEntrance(index: Int, enabled: Boolean = true): Modifier {
    val progress = remember { Animatable(if (enabled) 0f else 1f) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val rise = with(LocalDensity.current) { EntranceRise.toPx() }
    LaunchedEffect(Unit) {
        if (progress.value >= 1f) return@LaunchedEffect
        delay(index * EntranceStepMillis)
        progress.animateTo(1f, spec)
    }
    return graphicsLayer {
        val value = progress.value
        alpha = value.coerceIn(0f, 1f)
        translationY = (1f - value) * rise
    }
}

@Composable
internal fun TvMenuEntry(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    supporting: String? = null,
    progress: Float? = null,
    trailing: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val container by animateColorAsState(
        when {
            focused -> scheme.primary
            selected -> scheme.secondaryContainer
            else -> Color.Transparent
        },
        motion.fastEffectsSpec(),
        label = "entryContainer",
    )
    val contentColor by animateColorAsState(
        when {
            focused -> scheme.onPrimary
            selected -> scheme.onSecondaryContainer
            enabled -> scheme.onSurface
            else -> scheme.onSurface.copy(alpha = 0.38f)
        },
        motion.fastEffectsSpec(),
        label = "entryContent",
    )
    val scale by animateFloatAsState(
        when {
            pressed -> 0.96f
            focused -> 1.06f
            else -> 1f
        },
        motion.fastSpatialSpec(),
        label = "entryScale",
    )
    val nudge by animateDpAsState(if (focused) 4.dp else 0.dp, motion.fastSpatialSpec(), label = "entryNudge")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .shimmer(TvMenuEntrySkeletonShape)
            .clip(CircleShape)
            .background(container)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .heightIn(min = TvMenuEntryHeight)
            .padding(horizontal = 18.dp, vertical = 4.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.offset(x = nudge).size(22.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            supporting?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            progress?.let { fraction ->
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    color = contentColor,
                    trackColor = contentColor.copy(alpha = 0.3f),
                    drawStopIndicator = {},
                    modifier = Modifier.padding(top = 4.dp).width(TvProgressWidth).height(3.dp),
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.weight(1f).width(12.dp))
            Text(trailing, style = MaterialTheme.typography.labelLarge, color = contentColor.copy(alpha = 0.8f))
        }
    }
}

internal suspend fun FocusRequester.requestFocusWhenReady() {
    repeat(FocusAttempts) {
        withFrameNanos { }
        if (runCatching { requestFocus() }.getOrDefault(false)) return
    }
}

private const val FocusAttempts = 10

private val TvMenuEntryHeight = 38.dp

private val TvMenuEntrySkeletonShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val inset = with(density) { TvMenuEntrySkeletonInset.toPx() }
        return Outline.Rounded(RoundRect(0f, inset, size.width, size.height - inset, CornerRadius(size.height / 2)))
    }
}

private val TvMenuEntrySkeletonInset = 3.dp

private val TvProgressWidth = 120.dp

internal val TvPageStart = 56.dp

internal val TvPageTop = 40.dp
