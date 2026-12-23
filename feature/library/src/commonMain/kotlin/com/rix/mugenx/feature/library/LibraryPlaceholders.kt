package com.rix.mugenx.feature.library

import com.rix.mugenx.core.data.LibraryEntry
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.anilist.AniListListItem
import com.rix.mugenx.core.data.anilist.AniListMedia
import com.rix.mugenx.core.data.anilist.AniListStatus
import com.rix.mugenx.core.data.myanimelist.MyAnimeListListItem
import com.rix.mugenx.core.data.myanimelist.MyAnimeListMedia
import com.rix.mugenx.core.data.myanimelist.MyAnimeListStatus
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType

/**
 * Placeholder entries for the local library, AniList and MyAnimeList list skeletons.
 */

private const val PerStatus = 6

internal val placeholderLibrary: List<LibraryEntry> = LibraryStatus.entries.flatMap { status ->
    (1..PerStatus).map { n ->
        LibraryEntry(
            item = MediaItem(
                id = "placeholder-${status.name}-$n",
                sourceProviderId = "placeholder",
                type = MediaType.ANIME,
                title = "Titolo in caricamento",
                posterUrl = null,
                backdropUrl = null,
                year = null,
            ),
            status = status,
        )
    }
}

internal val placeholderAniList: List<AniListListItem> = AniListStatus.entries.flatMapIndexed { index, status ->
    (1..PerStatus).map { n ->
        AniListListItem(
            media = AniListMedia(id = -(index * 100 + n), title = "Titolo in caricamento", coverUrl = null, episodes = 12, entry = null),
            status = status,
            progress = 6,
            score = 8.0,
        )
    }
}

internal val placeholderMyAnimeList: List<MyAnimeListListItem> = MyAnimeListStatus.entries.flatMapIndexed { index, status ->
    (1..PerStatus).map { n ->
        MyAnimeListListItem(
            media = MyAnimeListMedia(id = -(index * 100 + n), title = "Titolo in caricamento", coverUrl = null, episodes = 12, entry = null),
            status = status,
            progress = 6,
            score = 8,
        )
    }
}
