package com.rix.mugenx.core.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.rix.mugenx.core.model.MediaItem

/**
 * Where the score shown for a title comes from. The app provides one backed by AniList (anime)
 * and TMDB (films and series); the default, used in previews, shows the extension's own score.
 */
interface ItemScores {
    @Composable
    fun scoreOf(item: MediaItem, fallback: Double?): Double?
}

private object ExtensionScores : ItemScores {
    @Composable
    override fun scoreOf(item: MediaItem, fallback: Double?): Double? = fallback
}

val LocalItemScores = staticCompositionLocalOf<ItemScores> { ExtensionScores }

@Composable
fun MediaItem.displayScore(fallback: Double? = score): Double? = LocalItemScores.current.scoreOf(this, fallback)
