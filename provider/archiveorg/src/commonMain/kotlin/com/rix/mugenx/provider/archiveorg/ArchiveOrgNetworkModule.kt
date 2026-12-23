package com.rix.mugenx.provider.archiveorg

import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json

/**
 * Factory for the Internet Archive API client.
 */

object ArchiveOrgNetworkModule {
    fun archiveOrgApi(client: HttpClient, json: Json): ArchiveOrgApi = ArchiveOrgApi(client, json)
}
