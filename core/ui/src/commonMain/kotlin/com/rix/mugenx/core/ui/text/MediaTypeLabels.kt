package com.rix.mugenx.core.ui.text

import org.jetbrains.compose.resources.StringResource
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.*

/** Display name of a media type ("Anime", "Film"...), shared by cards, badges and filters. */

fun MediaType.labelRes(): StringResource = when (this) {
    MediaType.MOVIE -> Res.string.media_type_movie
    MediaType.TV_SHOW -> Res.string.media_type_tv_show
    MediaType.EPISODE -> Res.string.media_type_episode
    MediaType.ANIME -> Res.string.media_type_anime
}
