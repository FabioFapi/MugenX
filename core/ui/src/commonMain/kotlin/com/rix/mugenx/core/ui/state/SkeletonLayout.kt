package com.rix.mugenx.core.ui.state

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.modifier.ShimmerProvider
import com.rix.mugenx.core.ui.text.asString

/**
 * Loading pattern of the app: LoadState (loading, success, error) and SkeletonLayout, which
 * renders placeholder data under the shimmer while loading, the real content on success and an
 * error view otherwise.
 */

@Immutable
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>

    data class Success<out T>(val data: T) : LoadState<T>

    data class Error(val message: UiText) : LoadState<Nothing>
}

val <T> LoadState<T>.dataOrNull: T?
    get() = (this as? LoadState.Success)?.data

@Composable
fun <T> SkeletonLayout(
    state: LoadState<T>,
    placeholder: () -> T,
    error: @Composable BoxScope.(message: String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(data: T) -> Unit,
) {
    ShimmerProvider(enabled = state is LoadState.Loading, modifier = modifier) {
        if (state is LoadState.Error) {
            error(state.message.asString())
        } else {
            val data = when (state) {
                is LoadState.Success -> state.data
                else -> remember { placeholder() }
            }
            content(data)
        }
    }
}
