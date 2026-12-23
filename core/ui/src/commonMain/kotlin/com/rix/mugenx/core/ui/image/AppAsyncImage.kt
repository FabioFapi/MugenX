package com.rix.mugenx.core.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.DefaultAlpha
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil3.compose.AsyncImage
import com.rix.mugenx.core.ui.modifier.shimmer
import kotlinx.coroutines.delay

/**
 * [AsyncImage] that does not give up after a failed load. Coil does not retry a failed request
 * by itself, so a screen that stays composed for a long time (the Home, root of the back stack)
 * would keep empty images after a moment without network, for example when the app comes back
 * from the background. Here a failed image is loaded again after [RetryDelaysMs], and once more
 * every time the screen is resumed.
 *
 * With [loadingShimmer] the image shimmers in that shape while its picture is on its way (also
 * during a retry); once loaded or given up, the picture or the background below shows.
 */
@Composable
fun AppAsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    alignment: Alignment = Alignment.Center,
    alpha: Float = DefaultAlpha,
    colorFilter: ColorFilter? = null,
    loadingShimmer: Shape? = null,
) {
    var attempt by remember(model) { mutableIntStateOf(0) }
    var failures by remember(model) { mutableIntStateOf(0) }
    var failed by remember(model) { mutableStateOf(false) }
    var loading by remember(model) { mutableStateOf(false) }

    if (failed && model != null && failures <= RetryDelaysMs.size) {
        LaunchedEffect(model, attempt) {
            delay(RetryDelaysMs[failures - 1])
            failed = false
            attempt++
        }
    }
    LifecycleResumeEffect(model) {
        if (failed) {
            failed = false
            failures = 0
            attempt++
        }
        onPauseOrDispose {}
    }

    key(attempt) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            modifier = if (loadingShimmer != null) {
                modifier.shimmer(loadingShimmer, visible = if (loading) true else null)
            } else {
                modifier
            },
            contentScale = contentScale,
            alignment = alignment,
            alpha = alpha,
            colorFilter = colorFilter,
            onLoading = { loading = true },
            onSuccess = {
                failures = 0
                loading = false
            },
            onError = {
                failures++
                failed = true
                loading = failures <= RetryDelaysMs.size
            },
        )
    }
}

private val RetryDelaysMs = longArrayOf(2_000, 8_000, 30_000)
