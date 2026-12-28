package com.rix.mugenx.core.sync

/**
 * Supabase project of the build, from local.properties (mugenx.supabaseUrl and
 * mugenx.supabaseKey), so a developer's own builds need no setup: adding an account goes
 * straight to email and password. Empty in published builds, where users enter their own project
 * (docs/CLOUD_SYNC.md). The Google client is the one of the app instead, the same for everybody;
 * without it Google Drive is not available.
 */
data class SyncConfig(
    val buildUrl: String = "",
    val buildAnonKey: String = "",
    val googleDrive: GoogleDriveConfig = GoogleDriveConfig(),
) {
    val buildProject: SupabaseProject?
        get() {
            val url = SupabaseProject.normalizeUrl(buildUrl) ?: return null
            return buildAnonKey.trim().takeIf { it.isNotEmpty() }?.let { SupabaseProject(url, it) }
        }
}
