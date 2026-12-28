package com.rix.mugenx.core.data.anilist

import com.rix.mugenx.core.common.ioDispatcher

import org.jetbrains.compose.resources.StringResource
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.resources.UiTextException
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import okio.IOException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.rix.mugenx.core.common.currentTimeMillis
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * GraphQL client for AniList (https://graphql.anilist.co) authenticated with the user's
 * token: viewer, media, list entries and characters, plus the anonymous MyAnimeList id lookup
 * used by AniSkip. AniList errors are raised as
 * AniListException carrying a user-facing message.
 */

class AniListException(
    override val uiText: UiText,
    val unauthorized: Boolean = false,
    val rateLimited: Boolean = false,
) : IOException((uiText as? UiText.Raw)?.text ?: uiText.toString()), UiTextException {
    constructor(message: StringResource, unauthorized: Boolean = false) : this(UiText.Res(message), unauthorized)
}

class AniListApi(
    private val httpClient: HttpClient,
    private val json: Json,
) {
    suspend fun viewer(token: String): AniListUser {
        val data = query(token, "query { Viewer { id name avatar { medium } } }")
        val v = data.obj("Viewer") ?: throw AniListException(Res.string.anilist_error_user_not_found)
        return AniListUser(v.int("id") ?: 0, v.str("name").orEmpty(), v.obj("avatar")?.str("medium"))
    }

    suspend fun media(token: String, mediaId: Int): AniListMedia? {
        val data = query(
            token,
            """
            query(${'$'}id: Int) { Media(id: ${'$'}id, type: ANIME) {
              id episodes title { userPreferred } coverImage { large }
              mediaListEntry { status progress score(format: POINT_10_DECIMAL) }
            } }
            """,
            buildJsonObject { put("id", mediaId) },
        )
        return data.obj("Media")?.toMedia()
    }

    suspend fun malId(mediaId: Int): Int? {
        val data = query(
            null,
            "query(${'$'}id: Int) { Media(id: ${'$'}id, type: ANIME) { idMal } }",
            buildJsonObject { put("id", mediaId) },
        )
        return data.obj("Media")?.int("idMal")
    }

    suspend fun reviewInfo(aniListId: Int?, malId: Int?, perPage: Int = 15): AniListReviewInfo? {
        if (aniListId == null && malId == null) return null
        val data = query(
            null,
            """
            query(${'$'}id: Int, ${'$'}idMal: Int, ${'$'}perPage: Int) { Media(id: ${'$'}id, idMal: ${'$'}idMal, type: ANIME) {
              id idMal siteUrl averageScore format seasonYear startDate { year month day }
              title { english romaji native } synonyms
              stats { scoreDistribution { amount } }
              reviews(sort: [RATING_DESC], perPage: ${'$'}perPage) {
                pageInfo { total }
                nodes { id summary body(asHtml: false) score createdAt siteUrl user { name avatar { medium } } }
              }
            } }
            """,
            buildJsonObject {
                aniListId?.let { put("id", it) }
                if (aniListId == null) malId?.let { put("idMal", it) }
                put("perPage", perPage)
            },
        )
        val media = data.obj("Media") ?: return null
        val title = media.obj("title")
        val synonyms = media.array("synonyms").mapNotNull { it.takeIf { e -> e !is JsonNull }?.jsonPrimitive?.contentOrNull }
        val reviews = media.obj("reviews")
        return AniListReviewInfo(
            mediaId = media.int("id") ?: aniListId ?: 0,
            malId = media.int("idMal") ?: malId,
            siteUrl = media.str("siteUrl"),
            titles = AniListTitles(
                titles = (listOfNotNull(title?.str("english"), title?.str("romaji"), title?.str("native")) + synonyms)
                    .map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                year = media.int("seasonYear") ?: media.obj("startDate")?.int("year"),
                isMovie = media.str("format") == "MOVIE",
                startMonth = media.obj("startDate")?.int("month"),
                startDate = media.obj("startDate")?.let { date ->
                    listOfNotNull(date.int("year"), date.int("month"), date.int("day")).takeIf { it.size == 3 }
                        ?.joinToString("-") { it.toString().padStart(2, '0') }
                },
            ),
            averageScore = media.int("averageScore"),
            scoreCount = media.obj("stats")?.array("scoreDistribution").orEmpty()
                .sumOf { (it as? JsonObject)?.int("amount") ?: 0 },
            reviews = reviews?.array("nodes").orEmpty().mapNotNull { node ->
                val r = node as? JsonObject ?: return@mapNotNull null
                AniListReview(
                    id = r.int("id") ?: return@mapNotNull null,
                    summary = r.str("summary"),
                    body = r.str("body").orEmpty(),
                    score = r.int("score"),
                    createdAtSeconds = r.int("createdAt")?.toLong(),
                    siteUrl = r.str("siteUrl"),
                    userName = r.obj("user")?.str("name").orEmpty(),
                    userAvatar = r.obj("user")?.obj("avatar")?.str("medium"),
                )
            },
            totalReviews = reviews?.obj("pageInfo")?.int("total") ?: 0,
        )
    }

    suspend fun airingSchedules(aniListIds: List<Int>, malIds: List<Int>, fromSeconds: Long, toSeconds: Long): List<AniListAiring> {
        val malToAniList = mutableMapOf<Int, Int>()
        if (malIds.isNotEmpty()) {
            malIds.distinct().chunked(PAGE_SIZE).forEach { chunk ->
                val data = query(
                    null,
                    """
                    query(${'$'}mal: [Int]) { Page(perPage: $PAGE_SIZE) { media(idMal_in: ${'$'}mal, type: ANIME) { id idMal } } }
                    """,
                    buildJsonObject { put("mal", kotlinx.serialization.json.JsonArray(chunk.map { kotlinx.serialization.json.JsonPrimitive(it) })) },
                    background = true,
                )
                data.obj("Page")?.array("media").orEmpty().forEach { node ->
                    val m = node as? JsonObject ?: return@forEach
                    val id = m.int("id") ?: return@forEach
                    m.int("idMal")?.let { malToAniList[it] = id }
                }
            }
        }
        val ids = (aniListIds + malToAniList.values).distinct()
        if (ids.isEmpty()) return emptyList()
        val aniListToMal = malToAniList.entries.associate { (mal, ani) -> ani to mal }
        val result = mutableListOf<AniListAiring>()
        ids.chunked(PAGE_SIZE).forEach { chunk ->
            var page = 1
            while (page <= MAX_SCHEDULE_PAGES) {
                val data = query(
                    null,
                    """
                    query(${'$'}ids: [Int], ${'$'}from: Int, ${'$'}to: Int, ${'$'}page: Int) {
                      Page(page: ${'$'}page, perPage: $PAGE_SIZE) {
                        pageInfo { hasNextPage }
                        airingSchedules(mediaId_in: ${'$'}ids, airingAt_greater: ${'$'}from, airingAt_lesser: ${'$'}to, sort: TIME) {
                          mediaId airingAt episode
                        }
                      }
                    }
                    """,
                    buildJsonObject {
                        put("ids", kotlinx.serialization.json.JsonArray(chunk.map { kotlinx.serialization.json.JsonPrimitive(it) }))
                        put("from", fromSeconds - 1)
                        put("to", toSeconds)
                        put("page", page)
                    },
                    background = true,
                )
                val pageObj = data.obj("Page")
                pageObj?.array("airingSchedules").orEmpty().forEach { node ->
                    val a = node as? JsonObject ?: return@forEach
                    val mediaId = a.int("mediaId") ?: return@forEach
                    result += AniListAiring(
                        mediaId = mediaId,
                        malId = aniListToMal[mediaId],
                        airingAtSeconds = a.int("airingAt")?.toLong() ?: return@forEach,
                        episode = a.int("episode"),
                    )
                }
                if (pageObj?.obj("pageInfo")?.str("hasNextPage") != "true") break
                page++
            }
        }
        return result
    }

    suspend fun airingAnime(fromSeconds: Long, toSeconds: Long): List<AniListScheduled> {
        val result = mutableListOf<AniListScheduled>()
        for (page in 1..MAX_AIRING_PAGES) {
            val data = query(
                null,
                """
                query(${'$'}from: Int, ${'$'}to: Int, ${'$'}page: Int) {
                  Page(page: ${'$'}page, perPage: $PAGE_SIZE) {
                    pageInfo { hasNextPage }
                    airingSchedules(airingAt_greater: ${'$'}from, airingAt_lesser: ${'$'}to, sort: TIME) {
                      airingAt episode
                      media { id isAdult popularity seasonYear startDate { year } title { english romaji native } synonyms }
                    }
                  }
                }
                """,
                buildJsonObject {
                    put("from", fromSeconds - 1)
                    put("to", toSeconds)
                    put("page", page)
                },
                background = true,
            ).obj("Page")
            data?.array("airingSchedules").orEmpty().forEach { node ->
                val airing = node as? JsonObject ?: return@forEach
                val media = airing.obj("media") ?: return@forEach
                if (media.str("isAdult") == "true") return@forEach
                val title = media.obj("title")
                result += AniListScheduled(
                    mediaId = media.int("id") ?: return@forEach,
                    titles = listOfNotNull(title?.str("english"), title?.str("romaji"), title?.str("native")).filter { it.isNotBlank() }.distinct(),
                    synonyms = media.array("synonyms").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.filter { it.isNotBlank() },
                    year = media.int("seasonYear") ?: media.obj("startDate")?.int("year"),
                    popularity = media.int("popularity") ?: 0,
                    airingAtSeconds = airing.int("airingAt")?.toLong() ?: return@forEach,
                    episode = airing.int("episode"),
                )
            }
            if (data?.obj("pageInfo")?.str("hasNextPage") != "true") break
        }
        return result
    }

    suspend fun searchScores(queries: List<String>, perQuery: Int = 5): List<List<AniListScoreCandidate>> {
        if (queries.isEmpty()) return emptyList()
        val params = queries.indices.joinToString(", ") { "${'$'}q$it: String" }
        val pages = queries.indices.joinToString("\n") { i ->
            "a$i: Page(perPage: $perQuery) { media(search: ${'$'}q$i, type: ANIME, sort: SEARCH_MATCH) { " +
                "id idMal averageScore popularity seasonYear startDate { year } title { english romaji native } synonyms } }"
        }
        val data = query(
            null,
            "query($params) {\n$pages\n}",
            buildJsonObject { queries.forEachIndexed { i, q -> put("q$i", q) } },
            background = true,
        )
        return queries.indices.map { i ->
            data.obj("a$i")?.array("media").orEmpty().mapNotNull { node ->
                val m = node as? JsonObject ?: return@mapNotNull null
                val title = m.obj("title")
                val synonyms = m.array("synonyms").mapNotNull { it.takeIf { e -> e !is JsonNull }?.jsonPrimitive?.contentOrNull }
                AniListScoreCandidate(
                    id = m.int("id") ?: return@mapNotNull null,
                    titles = (listOfNotNull(title?.str("english"), title?.str("romaji"), title?.str("native")) + synonyms)
                        .map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                    year = m.int("seasonYear") ?: m.obj("startDate")?.int("year"),
                    averageScore = m.int("averageScore"),
                    popularity = m.int("popularity") ?: 0,
                    malId = m.int("idMal"),
                )
            }
        }
    }

    suspend fun characters(token: String?, mediaId: Int, perPage: Int = 25): List<AniListCharacter> {
        val data = query(
            token,
            """
            query(${'$'}id: Int, ${'$'}perPage: Int) { Media(id: ${'$'}id, type: ANIME) {
              characters(sort: [ROLE, RELEVANCE, ID], perPage: ${'$'}perPage) { edges {
                role
                node { id name { userPreferred } image { large } }
                voiceActors(language: JAPANESE, sort: [RELEVANCE, ID]) { id name { userPreferred } image { large } }
              } }
            } }
            """,
            buildJsonObject {
                put("id", mediaId)
                put("perPage", perPage)
            },
        )
        val edges = data.obj("Media")?.obj("characters")?.get("edges")?.takeIf { it !is JsonNull }?.jsonArray.orEmpty()
        return edges.mapNotNull { e ->
            val edge = e.jsonObject
            val node = edge.obj("node") ?: return@mapNotNull null
            val actor = edge["voiceActors"]?.takeIf { it !is JsonNull }?.jsonArray?.firstOrNull()?.jsonObject
            AniListCharacter(
                id = node.int("id") ?: return@mapNotNull null,
                name = node.obj("name")?.str("userPreferred").orEmpty(),
                imageUrl = node.obj("image")?.str("large"),
                role = AniListCharacterRole.fromName(edge.str("role")),
                voiceActor = actor?.let {
                    AniListStaff(
                        id = it.int("id") ?: 0,
                        name = it.obj("name")?.str("userPreferred").orEmpty(),
                        imageUrl = it.obj("image")?.str("large"),
                    )
                },
            )
        }.distinctBy { it.id }
    }

    suspend fun searchStaff(name: String, perPage: Int = 10): List<AniListStaffProfile> {
        val data = query(
            null,
            """
            query(${'$'}name: String, ${'$'}perPage: Int) { Page(perPage: ${'$'}perPage) {
              staff(search: ${'$'}name, sort: SEARCH_MATCH) { id name { full } image { large } primaryOccupations favourites }
            } }
            """,
            buildJsonObject {
                put("name", name)
                put("perPage", perPage)
            },
        )
        return data.obj("Page")?.array("staff").orEmpty().mapNotNull { node ->
            val staff = node as? JsonObject ?: return@mapNotNull null
            AniListStaffProfile(
                id = staff.int("id") ?: return@mapNotNull null,
                name = staff.obj("name")?.str("full")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null,
                imageUrl = staff.obj("image")?.str("large")?.takeUnless { it.endsWith("/default.jpg") },
                occupations = staff.array("primaryOccupations").mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
                favourites = staff.int("favourites") ?: 0,
            )
        }
    }

    suspend fun directors(mediaId: Int): List<AniListStaff> {
        val data = query(
            null,
            """
            query(${'$'}id: Int) { Media(id: ${'$'}id, type: ANIME) {
              staff(sort: [RELEVANCE, ID], perPage: 25) { edges { role node { id name { full } image { large } } } }
            } }
            """,
            buildJsonObject { put("id", mediaId) },
        )
        return data.obj("Media")?.obj("staff")?.array("edges").orEmpty().mapNotNull { e ->
            val edge = e as? JsonObject ?: return@mapNotNull null
            if (edge.str("role") !in DIRECTOR_ROLES) return@mapNotNull null
            val staff = edge.obj("node") ?: return@mapNotNull null
            AniListStaff(
                id = staff.int("id") ?: return@mapNotNull null,
                name = staff.obj("name")?.str("full")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                imageUrl = staff.obj("image")?.str("large")?.takeUnless { it.endsWith("/default.jpg") },
            )
        }.distinctBy { it.id }
    }

    suspend fun staffCredits(staffId: Int): List<AniListStaffCredit> {
        val credits = LinkedHashMap<Int, AniListStaffCredit>()
        var first = 1
        while (first <= MAX_STAFF_PAGES) {
            val pages = first until first + STAFF_PAGES_PER_REQUEST
            val fields = pages.joinToString("\n") { page ->
                "s$page: staffMedia(type: ANIME, sort: POPULARITY_DESC, perPage: 25, page: $page) { " +
                    "pageInfo { hasNextPage } edges { staffRole node { ...title } } }\n" +
                    "c$page: characterMedia(sort: POPULARITY_DESC, perPage: 25, page: $page) { " +
                    "pageInfo { hasNextPage } edges { node { ...title } } }"
            }
            val data = query(
                null,
                "query(${'$'}id: Int) { Staff(id: ${'$'}id) {\n$fields\n} }\n" +
                    "fragment title on Media { id type format popularity averageScore seasonYear startDate { year } " +
                    "title { english romaji native } coverImage { large } }",
                buildJsonObject { put("id", staffId) },
            )
            val staff = data.obj("Staff") ?: break
            for (page in pages) {
                staff.obj("s$page")?.array("edges").orEmpty().forEach { credits.add(it, voiced = false) }
                staff.obj("c$page")?.array("edges").orEmpty().forEach { credits.add(it, voiced = true) }
            }
            val more = listOf("s", "c").any { staff.obj("$it${pages.last}")?.obj("pageInfo")?.str("hasNextPage") == "true" }
            if (!more) break
            first += STAFF_PAGES_PER_REQUEST
        }
        return credits.values.toList()
    }

    private fun MutableMap<Int, AniListStaffCredit>.add(element: JsonElement, voiced: Boolean) {
        val edge = element as? JsonObject ?: return
        val media = edge.obj("node")?.takeIf { it.str("type") == "ANIME" } ?: return
        val id = media.int("id") ?: return
        val roles = setOfNotNull(edge.str("staffRole"))
        val known = get(id)
        val title = media.obj("title")
        put(
            id,
            known?.copy(staffRoles = known.staffRoles + roles, voiced = known.voiced || voiced) ?: AniListStaffCredit(
                mediaId = id,
                titles = listOfNotNull(title?.str("english"), title?.str("romaji"), title?.str("native"))
                    .map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                year = media.int("seasonYear") ?: media.obj("startDate")?.int("year"),
                isMovie = media.str("format") == "MOVIE",
                coverUrl = media.obj("coverImage")?.str("large"),
                averageScore = media.int("averageScore"),
                popularity = media.int("popularity") ?: 0,
                staffRoles = roles,
                voiced = voiced,
            ),
        )
    }

    suspend fun saveEntry(token: String, mediaId: Int, status: AniListStatus?, progress: Int?, score: Double?): AniListEntry {
        val data = query(
            token,
            """
            mutation(${'$'}mediaId: Int, ${'$'}status: MediaListStatus, ${'$'}progress: Int, ${'$'}score: Float) {
              SaveMediaListEntry(mediaId: ${'$'}mediaId, status: ${'$'}status, progress: ${'$'}progress, score: ${'$'}score) {
                mediaId status progress score(format: POINT_10_DECIMAL)
              }
            }
            """,
            buildJsonObject {
                put("mediaId", mediaId)
                status?.let { put("status", it.name) }
                progress?.let { put("progress", it) }
                score?.let { put("score", it) }
            },
        )
        val e = data.obj("SaveMediaListEntry") ?: throw AniListException(Res.string.anilist_error_save_failed)
        return AniListEntry(e.int("mediaId") ?: mediaId, AniListStatus.fromName(e.str("status")), e.int("progress") ?: 0, e.double("score") ?: 0.0)
    }

    suspend fun deleteEntry(token: String, mediaId: Int) {
        val idData = query(
            token,
            "query(${'$'}id: Int) { Media(id: ${'$'}id) { mediaListEntry { id } } }",
            buildJsonObject { put("id", mediaId) },
        )
        val entryId = idData.obj("Media")?.obj("mediaListEntry")?.int("id") ?: return
        query(
            token,
            "mutation(${'$'}id: Int) { DeleteMediaListEntry(id: ${'$'}id) { deleted } }",
            buildJsonObject { put("id", entryId) },
        )
    }

    suspend fun animeList(token: String, userId: Int): List<AniListListItem> {
        val data = query(
            token,
            """
            query(${'$'}userId: Int) { MediaListCollection(userId: ${'$'}userId, type: ANIME) {
              lists { entries {
                status progress score(format: POINT_10_DECIMAL)
                media { id episodes title { userPreferred } coverImage { large } }
              } }
            } }
            """,
            buildJsonObject { put("userId", userId) },
        )
        val lists = data.obj("MediaListCollection")?.get("lists")?.takeIf { it !is JsonNull }?.jsonArray.orEmpty()
        return lists.flatMap { list ->
            list.jsonObject["entries"]?.takeIf { it !is JsonNull }?.jsonArray.orEmpty().mapNotNull { e ->
                val o = e.jsonObject
                val media = o.obj("media")?.toMedia() ?: return@mapNotNull null
                val status = AniListStatus.fromName(o.str("status")) ?: return@mapNotNull null
                AniListListItem(media, status, o.int("progress") ?: 0, o.double("score") ?: 0.0)
            }
        }.distinctBy { it.media.id }
    }

    private fun JsonObject.toMedia(): AniListMedia? {
        val id = int("id") ?: return null
        val entry = obj("mediaListEntry")?.let {
            AniListEntry(id, AniListStatus.fromName(it.str("status")), it.int("progress") ?: 0, it.double("score") ?: 0.0)
        }
        return AniListMedia(
            id = id,
            title = obj("title")?.str("userPreferred") ?: "Anime $id",
            coverUrl = obj("coverImage")?.str("large"),
            episodes = int("episodes"),
            entry = entry,
        )
    }

    private val limitLock = Mutex()
    private var remaining = Int.MAX_VALUE
    private var windowEndsAt = 0L
    private var blockedUntil = 0L

    private suspend fun awaitBudget(background: Boolean) {
        while (true) {
            val now = currentTimeMillis()
            val wait = limitLock.withLock {
                when {
                    blockedUntil > now -> blockedUntil - now
                    background && remaining <= BACKGROUND_RESERVE && windowEndsAt > now -> windowEndsAt - now
                    else -> 0L
                }
            }
            if (wait <= 0) return
            if (!background && wait > MAX_FOREGROUND_WAIT_MS) throw AniListException(Res.string.anilist_error_rate_limited)
            delay(wait)
        }
    }

    private suspend fun recordLimits(code: Int, remainingHeader: String?, retryAfterHeader: String?) = limitLock.withLock {
        val now = currentTimeMillis()
        remainingHeader?.toIntOrNull()?.let { left ->
            if (left > remaining || windowEndsAt <= now) windowEndsAt = now + WINDOW_MS
            remaining = left
        }
        if (code == 429) {
            val seconds = retryAfterHeader?.toLongOrNull() ?: (WINDOW_MS / 1000)
            blockedUntil = now + seconds * 1000
            remaining = 0
            windowEndsAt = maxOf(windowEndsAt, blockedUntil)
        }
    }

    private suspend fun query(token: String?, query: String, variables: JsonObject? = null, background: Boolean = false): JsonObject {
        repeat(if (background) 0 else 1) {
            try {
                return send(token, query, variables, background)
            } catch (e: AniListException) {
                if (!e.rateLimited) throw e
            }
        }
        return send(token, query, variables, background)
    }

    private suspend fun send(token: String?, query: String, variables: JsonObject?, background: Boolean): JsonObject =
        withContext(ioDispatcher) {
            awaitBudget(background)
            val body = buildJsonObject {
                put("query", query.trimIndent())
                if (variables != null) put("variables", variables)
            }.toString()
            val response = httpClient.post("https://graphql.anilist.co") {
                if (token != null) header("Authorization", "Bearer $token")
                header("Accept", "application/json")
                setBody(TextContent(body, ContentType.Application.Json))
            }
            val code = response.status.value
            recordLimits(code, response.headers["X-RateLimit-Remaining"], response.headers["Retry-After"])
            run {
                val text = response.bodyAsText()
                if (code == 401) throw AniListException(Res.string.anilist_error_expired, unauthorized = true)
                if (code == 429) throw AniListException(UiText.Res(Res.string.anilist_error_rate_limited), rateLimited = true)
                val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                    ?: throw AniListException(UiText.Res(Res.string.anilist_error_invalid_response, code))
                root["errors"]?.takeIf { it !is JsonNull }?.jsonArray?.firstOrNull()?.jsonObject?.let { err ->
                    val status = err.int("status")
                    throw AniListException(
                        UiText.Res(Res.string.anilist_error_server, err.str("message").orEmpty()),
                        unauthorized = status == 401 || status == 400 && text.contains("Invalid token"),
                        rateLimited = status == 429,
                    )
                }
                root.obj("data") ?: throw AniListException(Res.string.anilist_error_no_data)
            }
        }

    private companion object {
        const val WINDOW_MS = 60_000L
        const val BACKGROUND_RESERVE = 10
        const val MAX_FOREGROUND_WAIT_MS = 15_000L
        const val PAGE_SIZE = 50
        const val MAX_SCHEDULE_PAGES = 4
        const val MAX_AIRING_PAGES = 6
        const val STAFF_PAGES_PER_REQUEST = 4
        const val MAX_STAFF_PAGES = 8
        val DIRECTOR_ROLES = setOf("Director", "Chief Director", "Series Director")
    }
}

private fun JsonObject.obj(key: String): JsonObject? = (this[key] as? JsonObject)
private fun JsonObject.array(key: String): List<JsonElement> = (this[key] as? kotlinx.serialization.json.JsonArray).orEmpty()
private fun JsonObject.str(key: String): String? = (this[key] as? JsonElement)?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull
private fun JsonObject.int(key: String): Int? = (this[key] as? JsonElement)?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull
private fun JsonObject.double(key: String): Double? = (this[key] as? JsonElement)?.takeIf { it !is JsonNull }?.jsonPrimitive?.doubleOrNull
