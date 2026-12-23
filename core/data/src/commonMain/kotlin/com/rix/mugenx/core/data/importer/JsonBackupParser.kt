package com.rix.mugenx.core.data.importer

import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.LocalizedException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * JSON backups of other apps (.txt / .json): `{"datastore": {...}, "settings": {...}}`, each a
 * set of typed maps ("_Bool", "_Int", "_String", "_Long", "_Float", "_StringSet") copied from
 * SharedPreferences. Only "datastore" is read. Its keys are "<account>/<folder>/<id>" and
 * the app stores values as JSON text:
 * - result_watch_state_data/<id>: the bookmark (BookmarkedData: name, url, apiName, type,
 *   posterUrl, year, syncData…), with its status in result_watch_state/<id> (WatchType:
 *   0 watching, 1 completed, 2 on hold, 3 dropped, 4 plan to watch, 5 none);
 * - result_favorites_state_data/<id> and result_subscribed_state_data/<id>: favourites and
 *   followed series, imported into the categories "Favorites" and "Subscribed";
 * - result_resume_watching_2/<id>: what to resume (parentId, episodeId, episode, season), with
 *   its position in video_pos_dur/<episodeId> ({position, duration} in ms).
 * Episodes before the one to resume count as watched (the app keys watched episodes by an
 * internal id that does not tell their number).
 */
internal object JsonBackupParser {
    const val FAVORITES_CATEGORY = "Favorites"
    const val SUBSCRIBED_CATEGORY = "Subscribed"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val KEY = Regex("""^(?:(\d+)/)?([a-z_0-9]+)/(-?\d+)$""")

    fun parse(text: String): ExternalBackup {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrElse { throw LocalizedException(Res.string.import_error_corrupt) }
        val datastore = root["datastore"] as? JsonObject ?: throw LocalizedException(Res.string.import_error_unknown_format)

        val values = mutableMapOf<String, JsonElement>()
        datastore.values.forEach { map -> (map as? JsonObject)?.forEach { (key, value) -> values[key] = value } }

        val folders = mutableMapOf<String, MutableMap<String, JsonElement>>()
        values.forEach { (key, value) ->
            val match = KEY.matchEntire(key) ?: return@forEach
            folders.getOrPut(match.groupValues[2]) { mutableMapOf() }.putIfAbsent(match.groupValues[3], value)
        }

        val bookmarks = folders["result_watch_state_data"].orEmpty()
        val favorites = folders["result_favorites_state_data"].orEmpty()
        val subscribed = folders["result_subscribed_state_data"].orEmpty()
        val states = folders["result_watch_state"].orEmpty()
        val resumes = folders["result_resume_watching_2"].orEmpty().values.mapNotNull { it.asObject() }
        val positions = folders["video_pos_dur"].orEmpty()

        val ids = (bookmarks.keys + favorites.keys + subscribed.keys).distinct()
        val titles = ids.mapNotNull { id ->
            val data = (bookmarks[id] ?: favorites[id] ?: subscribed[id])?.asObject() ?: return@mapNotNull null
            val name = data.str("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val watchType = states[id]?.asInt()
            val categories = buildList {
                if (id in favorites) add(FAVORITES_CATEGORY)
                if (id in subscribed) add(SUBSCRIBED_CATEGORY)
            }
            val resume = resumes.firstOrNull { it.int("parentId")?.toString() == id }?.let { r ->
                val pos = r.int("episodeId")?.let { positions[it.toString()]?.asObject() }
                ExternalResume(
                    season = r.int("season"),
                    episode = r.int("episode"),
                    positionMs = pos?.long("position") ?: 0L,
                    durationMs = pos?.long("duration") ?: 0L,
                )
            }
            val sync = (data["syncData"] as? JsonObject).orEmpty()
            ExternalTitle(
                key = "json:$id",
                title = name,
                posterUrl = data.str("posterUrl"),
                year = data.int("year"),
                type = mediaType(data.str("type")),
                status = status(watchType, resume),
                categories = categories,
                watchedEpisodes = resume?.episode?.let { (1 until it).toSet() }.orEmpty(),
                season = resume?.season,
                resume = resume?.takeIf { it.positionMs > 0 },
                aniListId = sync.idFor("anilist"),
                malId = sync.idFor("mal") ?: sync.idFor("myanimelist"),
                sourceName = data.str("apiName"),
            )
        }
        val usedCategories = listOf(FAVORITES_CATEGORY, SUBSCRIBED_CATEGORY).filter { c -> titles.any { c in it.categories } }
        return ExternalBackup(ExternalBackupFormat.JSON, titles, usedCategories)
    }

    private fun status(watchType: Int?, resume: ExternalResume?): LibraryStatus = when (watchType) {
        0 -> LibraryStatus.WATCHING
        1 -> LibraryStatus.COMPLETED
        2 -> LibraryStatus.ON_HOLD
        3 -> LibraryStatus.DROPPED
        4 -> LibraryStatus.PLAN_TO_WATCH
        else -> if (resume != null) LibraryStatus.WATCHING else LibraryStatus.PLAN_TO_WATCH
    }

    private fun mediaType(type: String?): MediaType? = when (type?.lowercase()) {
        "anime", "ova", "animemovie" -> MediaType.ANIME
        "movie", "documentary" -> MediaType.MOVIE
        "tvseries", "cartoon", "asiandrama" -> MediaType.TV_SHOW
        else -> null
    }

    private fun Map<String, JsonElement>.idFor(name: String): Int? =
        entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.asString()?.trim()?.toIntOrNull()

    private fun JsonElement.asString(): String? = (this as? JsonPrimitive)?.takeIf { this !is JsonNull }?.contentOrNull

    private fun JsonElement.asObject(): JsonObject? = this as? JsonObject
        ?: asString()?.let { runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull() }

    private fun JsonElement.asInt(): Int? = (this as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() }

    private fun JsonObject.str(key: String): String? = this[key]?.asString()?.takeIf { it.isNotBlank() }
    private fun JsonObject.int(key: String): Int? = this[key]?.asInt()
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
}
