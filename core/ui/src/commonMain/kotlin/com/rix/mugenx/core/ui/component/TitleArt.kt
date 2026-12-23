package com.rix.mugenx.core.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.rix.mugenx.core.model.MediaItem

/**
 * Where the title and pictures shown for a provider's title come from. The app provides one
 * backed by TMDB (the title's localized name, poster and background); the default, used in
 * previews and without TMDB, shows the provider's own.
 */
interface TitleArtSource {
    @Composable
    fun artOf(item: MediaItem): MediaItem
}

private object ProviderArt : TitleArtSource {
    @Composable
    override fun artOf(item: MediaItem): MediaItem = item
}

val LocalTitleArt = staticCompositionLocalOf<TitleArtSource> { ProviderArt }

@Composable
fun MediaItem.withTitleArt(): MediaItem = LocalTitleArt.current.artOf(this)
