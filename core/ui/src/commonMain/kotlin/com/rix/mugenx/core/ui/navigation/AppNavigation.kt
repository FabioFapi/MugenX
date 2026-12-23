package com.rix.mugenx.core.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay

/**
 * Shared Navigation 3 setup: forward, back and predictive back transitions, the entry
 * decorators (saveable state, ViewModels, opaque screen background with rounded corners while
 * leaving) and AppNavDisplay, which wires them together.
 */

private const val DurationMs = 350

private const val ParallaxDivisor = 4

private const val PredictiveScale = 0.9f

private val ExitCornerRadius = 28.dp

typealias NavTransitionScope<T> = AnimatedContentTransitionScope<Scene<T>>

private fun fadeThrough(): ContentTransform =
    fadeIn(tween(DurationMs)) togetherWith fadeOut(tween(DurationMs))

private fun slideForward(): ContentTransform =
    (slideInHorizontally(tween(DurationMs)) { it } + fadeIn(tween(DurationMs))) togetherWith
        (slideOutHorizontally(tween(DurationMs)) { -it / ParallaxDivisor } + fadeOut(tween(DurationMs)))

private fun slideBack(): ContentTransform =
    (slideInHorizontally(tween(DurationMs)) { -it / ParallaxDivisor } + fadeIn(tween(DurationMs))) togetherWith
        (slideOutHorizontally(tween(DurationMs)) { it } + fadeOut(tween(DurationMs)))

fun <T : Any> appTransitionSpec(
    isTabSwitch: NavTransitionScope<T>.() -> Boolean = { false },
): NavTransitionScope<T>.() -> ContentTransform = {
    if (isTabSwitch()) fadeThrough() else slideForward()
}

fun <T : Any> appPopTransitionSpec(
    isTabSwitch: NavTransitionScope<T>.() -> Boolean = { false },
): NavTransitionScope<T>.() -> ContentTransform = {
    if (isTabSwitch()) fadeThrough() else slideBack()
}

fun <T : Any> appPredictivePopTransitionSpec(): NavTransitionScope<T>.(Int) -> ContentTransform = {
    EnterTransition.None togetherWith scaleOut(targetScale = PredictiveScale)
}

@Composable
fun <T : Any> rememberScreenBackgroundDecorator(): NavEntryDecorator<T> {
    val color = MaterialTheme.colorScheme.background
    return remember(color) {
        NavEntryDecorator { entry ->
            val transition = LocalNavAnimatedContentScope.current.transition
            val corner by transition.animateDp(label = "screenCorner") { state ->
                if (state == EnterExitState.PostExit) ExitCornerRadius else 0.dp
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        shape = RoundedCornerShape(corner)
                        clip = corner > 0.dp
                    }
                    .background(color),
            ) {
                entry.Content()
            }
        }
    }
}

@Composable
fun <T : Any> rememberAppEntryDecorators(): List<NavEntryDecorator<T>> = listOf(
    rememberSaveableStateHolderNavEntryDecorator(),
    rememberViewModelStoreNavEntryDecorator(),
    rememberScreenBackgroundDecorator(),
)

@Composable
fun <T : Any> AppNavDisplay(
    entries: List<NavEntry<T>>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isTabSwitch: NavTransitionScope<T>.() -> Boolean = { false },
) {
    NavDisplay(
        entries = entries,
        onBack = onBack,
        modifier = modifier,
        transitionSpec = appTransitionSpec(isTabSwitch),
        popTransitionSpec = appPopTransitionSpec(isTabSwitch),
        predictivePopTransitionSpec = appPredictivePopTransitionSpec(),
    )
}

@Composable
fun <T : Any> AppNavDisplay(
    backStack: List<T>,
    onBack: () -> Unit,
    entryProvider: (key: T) -> NavEntry<T>,
    modifier: Modifier = Modifier,
) {
    val entries = rememberDecoratedNavEntries(
        backStack = backStack,
        entryDecorators = rememberAppEntryDecorators(),
        entryProvider = entryProvider,
    )
    AppNavDisplay(entries = entries, onBack = onBack, modifier = modifier)
}
