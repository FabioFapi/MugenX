package com.rix.mugenx.core.data.anilist

import org.jetbrains.compose.resources.StringResource
import com.rix.mugenx.core.resources.*

/**
 * AniList domain models: list status, linked user, list entries, media, list items,
 * characters, their roles and voice actors.
 */

enum class AniListStatus(val labelRes: StringResource) {
    CURRENT(Res.string.anilist_status_current),
    PLANNING(Res.string.anilist_status_planning),
    COMPLETED(Res.string.anilist_status_completed),
    PAUSED(Res.string.anilist_status_paused),
    DROPPED(Res.string.anilist_status_dropped),
    REPEATING(Res.string.anilist_status_repeating),
    ;

    companion object {
        fun fromName(name: String?): AniListStatus? = entries.firstOrNull { it.name == name }
    }
}

data class AniListUser(val id: Int, val name: String, val avatarUrl: String?)

data class AniListEntry(
    val mediaId: Int,
    val status: AniListStatus?,
    val progress: Int,
    val score: Double,
)

data class AniListMedia(
    val id: Int,
    val title: String,
    val coverUrl: String?,
    val episodes: Int?,
    val entry: AniListEntry?,
)

data class AniListListItem(
    val media: AniListMedia,
    val status: AniListStatus,
    val progress: Int,
    val score: Double,
)

enum class AniListCharacterRole(val labelRes: StringResource) {
    MAIN(Res.string.anilist_role_main),
    SUPPORTING(Res.string.anilist_role_supporting),
    BACKGROUND(Res.string.anilist_role_background),
    ;

    companion object {
        fun fromName(name: String?): AniListCharacterRole? = entries.firstOrNull { it.name == name }
    }
}

data class AniListStaff(val id: Int, val name: String, val imageUrl: String?)

data class AniListStaffProfile(
    val id: Int,
    val name: String,
    val imageUrl: String?,
    val occupations: List<String>,
    val favourites: Int,
)

data class AniListStaffCredit(
    val mediaId: Int,
    val titles: List<String>,
    val year: Int?,
    val isMovie: Boolean,
    val coverUrl: String?,
    val averageScore: Int?,
    val popularity: Int,
    val staffRoles: Set<String>,
    val voiced: Boolean,
)

data class AniListCharacter(
    val id: Int,
    val name: String,
    val imageUrl: String?,
    val role: AniListCharacterRole?,
    val voiceActor: AniListStaff?,
)

data class AniListScheduled(
    val mediaId: Int,
    val titles: List<String>,
    val synonyms: List<String>,
    val year: Int?,
    val popularity: Int,
    val airingAtSeconds: Long,
    val episode: Int?,
)

data class AniListAiring(val mediaId: Int, val malId: Int?, val airingAtSeconds: Long, val episode: Int?)

data class AniListTitles(
    val titles: List<String>,
    val year: Int?,
    val isMovie: Boolean,
    val startMonth: Int? = null,
    val startDate: String? = null,
)

data class AniListReviewInfo(
    val mediaId: Int,
    val malId: Int? = null,
    val siteUrl: String?,
    val titles: AniListTitles,
    val averageScore: Int?,
    val scoreCount: Int,
    val reviews: List<AniListReview>,
    val totalReviews: Int,
)

data class AniListReview(
    val id: Int,
    val summary: String?,
    val body: String,
    val score: Int?,
    val createdAtSeconds: Long?,
    val siteUrl: String?,
    val userName: String,
    val userAvatar: String?,
)

data class AniListScoreCandidate(
    val id: Int,
    val titles: List<String>,
    val year: Int?,
    val averageScore: Int?,
    val popularity: Int = 0,
    val malId: Int? = null,
)
