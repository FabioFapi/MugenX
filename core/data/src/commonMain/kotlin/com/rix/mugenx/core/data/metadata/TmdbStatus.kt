package com.rix.mugenx.core.data.metadata

import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.tmdb_status_canceled
import com.rix.mugenx.core.resources.tmdb_status_ended
import com.rix.mugenx.core.resources.tmdb_status_ongoing
import com.rix.mugenx.core.resources.tmdb_status_upcoming
import org.jetbrains.compose.resources.getString

/**
 * TMDB's release status ("Returning Series", "Ended"…) in the app language. A released film has
 * no status worth a badge, so it gives null (the source's status, if any, stays).
 */
internal object TmdbStatus {
    suspend fun label(status: String?): String? = when (status?.trim()?.lowercase()) {
        "returning series", "pilot" -> getString(Res.string.tmdb_status_ongoing)
        "ended" -> getString(Res.string.tmdb_status_ended)
        "canceled", "cancelled" -> getString(Res.string.tmdb_status_canceled)
        "in production", "planned", "post production", "rumored" -> getString(Res.string.tmdb_status_upcoming)
        else -> null
    }
}
