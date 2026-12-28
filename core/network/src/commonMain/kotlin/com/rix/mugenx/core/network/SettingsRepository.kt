package com.rix.mugenx.core.network

import org.jetbrains.compose.resources.StringResource
import com.rix.mugenx.core.resources.*
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.CoroutineScope
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.common.runBlockingCompat
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * User preferences stored in DataStore and exposed as a single AppPreferences flow:
 * theme, language, layout, player, subtitles, buffering, DNS, downloads, search and library options.
 * The Home layout is one preference per source, written by the data layer in its own format.
 * [SettingsRepository.resetSection] puts one settings page back to its defaults.
 */

enum class DarkModeOption { SYSTEM, LIGHT, DARK }
enum class AppLocaleOption { SYSTEM, ITALIAN, ENGLISH, GERMAN, SPANISH, FRENCH }
enum class ResizeModeOption { FIT, FILL, ZOOM }
enum class ContentLayoutOption { GRID, LIST }

enum class SubtitleColorOption(val argb: Long) {
    WHITE(0xFFFFFFFF),
    LIGHT_GREY(0xFFD0D0D0),
    YELLOW(0xFFFFFF00),
    CYAN(0xFF00E5FF),
    GREEN(0xFF76FF03),
    PINK(0xFFFF80AB),
}

enum class SubtitleEdgeOption { NONE, OUTLINE, SHADOW }

enum class SubtitleBackgroundOption(val alpha: Float) { NONE(0f), TRANSLUCENT(0.5f), OPAQUE(1f) }

data class SubtitleStyle(
    val scalePercent: Int = DEFAULT_SCALE,
    val color: SubtitleColorOption = SubtitleColorOption.WHITE,
    val edge: SubtitleEdgeOption = SubtitleEdgeOption.OUTLINE,
    val background: SubtitleBackgroundOption = SubtitleBackgroundOption.NONE,
    val bold: Boolean = false,
) {
    companion object {
        const val DEFAULT_SCALE = 100
        const val MIN_SCALE = 50
        const val MAX_SCALE = 200
    }
}
enum class DnsProviderOption { SYSTEM, CLOUDFLARE, GOOGLE, ADGUARD, DNS_WATCH, QUAD9, DNS_SB, CANADIAN_SHIELD }
enum class BufferSizeOption { SHORT, MEDIUM, LONG }
enum class PosterSizeOption(val scale: Float) {
    SMALL(0.8f), MEDIUM(1f), LARGE(1.25f);

    companion object {
        fun defaultFor(isTv: Boolean): PosterSizeOption = if (isTv) SMALL else MEDIUM
    }
}
enum class AnimeRatingOption { ANILIST, MYANIMELIST, BOTH }
enum class LibrarySortOption { RECENTLY_ADDED, TITLE, STATUS }

enum class SearchResultsViewOption { BY_PROVIDER, GRID }
enum class PrimaryColorOption(val argb: Long, val labelRes: StringResource) {
    GOLD(0xFFB98F1C, Res.string.color_gold),
    PURPLE(0xFF6750A4, Res.string.color_purple),
    INDIGO(0xFF3F51B5, Res.string.color_indigo),
    BLUE(0xFF1E88E5, Res.string.color_blue),
    CYAN(0xFF00ACC1, Res.string.color_cyan),
    TEAL(0xFF00897B, Res.string.color_teal),
    GREEN(0xFF43A047, Res.string.color_green),
    LIME(0xFF9E9D24, Res.string.color_lime),
    ORANGE(0xFFF4511E, Res.string.color_orange),
    RED(0xFFE53935, Res.string.color_red),
    PINK(0xFFD81B60, Res.string.color_pink),
    BROWN(0xFF795548, Res.string.color_brown),
    GREY(0xFF607D8B, Res.string.color_grey),

    CUSTOM(0xFFB98F1C, Res.string.color_custom),
}

data class AppPreferences(
    val useDynamicColor: Boolean = false,
    val darkMode: DarkModeOption = DarkModeOption.SYSTEM,
    val usePureBlack: Boolean = false,
    val expressiveAvatars: Boolean = true,
    val animeRating: AnimeRatingOption = AnimeRatingOption.ANILIST,
    val contentLayout: ContentLayoutOption = ContentLayoutOption.GRID,
    val confirmExit: Boolean = false,
    val posterSize: PosterSizeOption? = null,
    val primaryColor: PrimaryColorOption = PrimaryColorOption.GOLD,
    val customPrimaryColor: Long = PrimaryColorOption.GOLD.argb,
    val appLocale: AppLocaleOption = AppLocaleOption.SYSTEM,
    val dnsProvider: DnsProviderOption = DnsProviderOption.SYSTEM,
    val maxParallelDownloads: Int = 2,
    val resizeMode: ResizeModeOption = ResizeModeOption.FIT,
    val playbackSpeed: Float = 1f,
    val useExternalPlayer: Boolean = false,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val preferredAudioLanguage: String? = null,
    val preferredSubtitleLanguage: String? = null,
    val externalPlayer: String? = null,
    val bufferSize: BufferSizeOption = BufferSizeOption.MEDIUM,
    val preferSoftwareDecoding: Boolean = false,
    val autoplayNext: Boolean = true,
    val pictureInPicture: Boolean = true,
    val playerGestures: Boolean = true,
    val swipeSeek: Boolean = true,
    val longPressSpeedUp: Boolean = true,
    val doubleTapSeek: Boolean = true,
    val seekSeconds: Int = 10,
    val aniListAutoProgress: Boolean = true,
    val myAnimeListAutoProgress: Boolean = true,
    val kitsuAutoProgress: Boolean = true,
    val simklAutoProgress: Boolean = true,
    val aniSkipAuto: Boolean = false,
    val homeProviderFilter: String? = null,
    val homeLayouts: Map<String, String> = emptyMap(),
    val hiddenHomeRows: Set<String> = emptySet(),
    val searchSuggestions: Boolean = true,
    val searchResultsView: SearchResultsViewOption = SearchResultsViewOption.BY_PROVIDER,
    val searchShowRecentItems: Boolean = true,
    val searchProviderIds: Set<String> = emptySet(),
    val searchType: String? = null,
    val pluginAutoUpdate: Boolean = true,
    val librarySort: LibrarySortOption = LibrarySortOption.RECENTLY_ADDED,
    val libraryLayout: ContentLayoutOption = ContentLayoutOption.GRID,
    val episodeUpdateCheck: Boolean = true,
    val incognito: Boolean = false,
    val playerVolume: Float = 1f,
    val appUpdateCheck: Boolean = true,
    val backgroundPlayback: Boolean = true,
    val closeToTray: Boolean = true,
    val watchedPercent: Int = DEFAULT_WATCHED_PERCENT,
    val downloadOnlyOnWifi: Boolean = false,
    val deleteWatchedDownloads: Boolean = false,
    val autoDownloadNewEpisodes: Boolean = false,
    val downloadFolder: String? = null,
    val userAgent: String? = null,
    val verboseNetworkLog: Boolean = false,
) {
    val primarySeedArgb: Long
        get() = if (primaryColor == PrimaryColorOption.CUSTOM) customPrimaryColor else primaryColor.argb
}

const val SETTINGS_STORE_NAME = "settings"

const val SUBTITLES_OFF = "off"

const val DEFAULT_WATCHED_PERCENT = 90
const val MIN_WATCHED_PERCENT = 50

enum class SettingsSection { GENERAL, APPEARANCE, PLAYER, SUBTITLES, DOWNLOADS, NETWORK }

const val MAX_PLAYER_VOLUME = 2f

private object Keys {
    val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    val DARK_MODE = stringPreferencesKey("dark_mode")
    val PURE_BLACK = booleanPreferencesKey("pure_black")
    val EXPRESSIVE_AVATARS = booleanPreferencesKey("expressive_avatars")
    val ANIME_RATING = stringPreferencesKey("anime_rating")
    val CONTENT_LAYOUT = stringPreferencesKey("content_layout")
    val CONFIRM_EXIT = booleanPreferencesKey("confirm_exit")
    val POSTER_SIZE = stringPreferencesKey("poster_size")
    val PRIMARY_COLOR = stringPreferencesKey("primary_color")
    val PRIMARY_COLOR_CUSTOM = longPreferencesKey("primary_color_custom")
    val APP_LOCALE = stringPreferencesKey("app_locale")
    val DNS_PROVIDER = stringPreferencesKey("dns_provider")
    val MAX_PARALLEL_DOWNLOADS = intPreferencesKey("max_parallel_downloads")
    val RESIZE_MODE = stringPreferencesKey("resize_mode")
    val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
    val USE_EXTERNAL_PLAYER = booleanPreferencesKey("use_external_player")
    val SUBTITLE_SIZE = stringPreferencesKey("subtitle_size")
    val SUBTITLE_SCALE = intPreferencesKey("subtitle_scale")
    val SUBTITLE_COLOR = stringPreferencesKey("subtitle_color")
    val SUBTITLE_EDGE = stringPreferencesKey("subtitle_edge")
    val SUBTITLE_BACKGROUND = stringPreferencesKey("subtitle_background")
    val SUBTITLE_BOLD = booleanPreferencesKey("subtitle_bold")
    val PREFERRED_AUDIO_LANGUAGE = stringPreferencesKey("preferred_audio_language")
    val PREFERRED_SUBTITLE_LANGUAGE = stringPreferencesKey("preferred_subtitle_language")
    val EXTERNAL_PLAYER = stringPreferencesKey("external_player")
    val BUFFER_SIZE = stringPreferencesKey("buffer_size")
    val PREFER_SOFTWARE_DECODING = booleanPreferencesKey("prefer_software_decoding")
    val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
    val PICTURE_IN_PICTURE = booleanPreferencesKey("picture_in_picture")
    val PLAYER_GESTURES = booleanPreferencesKey("player_gestures")
    val SWIPE_SEEK = booleanPreferencesKey("swipe_seek")
    val LONG_PRESS_SPEED_UP = booleanPreferencesKey("long_press_speed_up")
    val DOUBLE_TAP_SEEK = booleanPreferencesKey("double_tap_seek")
    val SEEK_SECONDS = intPreferencesKey("seek_seconds")
    val ANILIST_AUTO_PROGRESS = booleanPreferencesKey("anilist_auto_progress")
    val MYANIMELIST_AUTO_PROGRESS = booleanPreferencesKey("myanimelist_auto_progress")
    val KITSU_AUTO_PROGRESS = booleanPreferencesKey("kitsu_auto_progress")
    val SIMKL_AUTO_PROGRESS = booleanPreferencesKey("simkl_auto_progress")
    val ANISKIP_AUTO = booleanPreferencesKey("aniskip_auto")
    val HOME_PROVIDER_FILTER = stringPreferencesKey("home_provider_filter")
    val HIDDEN_HOME_ROWS = stringSetPreferencesKey("hidden_home_rows")
    const val HOME_LAYOUT_PREFIX = "home_layout/"
    fun homeLayout(providerId: String) = stringPreferencesKey(HOME_LAYOUT_PREFIX + providerId)
    val SEARCH_SUGGESTIONS = booleanPreferencesKey("search_suggestions")
    val SEARCH_RESULTS_VIEW = stringPreferencesKey("search_results_view")
    val SEARCH_SHOW_RECENT_ITEMS = booleanPreferencesKey("search_show_recent_items")
    val SEARCH_PROVIDER_IDS = stringSetPreferencesKey("search_provider_ids")
    val SEARCH_TYPE = stringPreferencesKey("search_type")
    val PLUGIN_AUTO_UPDATE = booleanPreferencesKey("plugin_auto_update")
    val LIBRARY_SORT = stringPreferencesKey("library_sort")
    val LIBRARY_LAYOUT = stringPreferencesKey("library_layout")
    val EPISODE_UPDATE_CHECK = booleanPreferencesKey("episode_update_check")
    val INCOGNITO = booleanPreferencesKey("incognito")
    val PLAYER_VOLUME = floatPreferencesKey("player_volume")
    val APP_UPDATE_CHECK = booleanPreferencesKey("app_update_check")
    val BACKGROUND_PLAYBACK = booleanPreferencesKey("background_playback")
    val CLOSE_TO_TRAY = booleanPreferencesKey("close_to_tray")
    val WATCHED_PERCENT = intPreferencesKey("watched_percent")
    val DOWNLOAD_ONLY_ON_WIFI = booleanPreferencesKey("download_only_on_wifi")
    val DELETE_WATCHED_DOWNLOADS = booleanPreferencesKey("delete_watched_downloads")
    val AUTO_DOWNLOAD_NEW_EPISODES = booleanPreferencesKey("auto_download_new_episodes")
    val DOWNLOAD_FOLDER = stringPreferencesKey("download_folder")
    val USER_AGENT = stringPreferencesKey("user_agent")
    val VERBOSE_NETWORK_LOG = booleanPreferencesKey("verbose_network_log")

    fun of(section: SettingsSection): List<Preferences.Key<*>> = when (section) {
        SettingsSection.GENERAL -> listOf(
            SEARCH_SUGGESTIONS, SEARCH_RESULTS_VIEW, SEARCH_SHOW_RECENT_ITEMS, EPISODE_UPDATE_CHECK, INCOGNITO,
            CLOSE_TO_TRAY,
        )
        SettingsSection.APPEARANCE -> listOf(
            DYNAMIC_COLOR, DARK_MODE, PURE_BLACK, CONTENT_LAYOUT, LIBRARY_LAYOUT, CONFIRM_EXIT, POSTER_SIZE, PRIMARY_COLOR,
            PRIMARY_COLOR_CUSTOM, EXPRESSIVE_AVATARS, ANIME_RATING,
        )
        SettingsSection.PLAYER -> listOf(
            RESIZE_MODE, PLAYBACK_SPEED, USE_EXTERNAL_PLAYER, EXTERNAL_PLAYER, BUFFER_SIZE, PREFER_SOFTWARE_DECODING,
            AUTOPLAY_NEXT, PICTURE_IN_PICTURE, PLAYER_GESTURES, SWIPE_SEEK, LONG_PRESS_SPEED_UP, DOUBLE_TAP_SEEK,
            SEEK_SECONDS, ANISKIP_AUTO, BACKGROUND_PLAYBACK, WATCHED_PERCENT, PREFERRED_AUDIO_LANGUAGE,
            PREFERRED_SUBTITLE_LANGUAGE,
        )
        SettingsSection.SUBTITLES -> listOf(
            SUBTITLE_SIZE, SUBTITLE_SCALE, SUBTITLE_COLOR, SUBTITLE_EDGE, SUBTITLE_BACKGROUND, SUBTITLE_BOLD,
        )
        SettingsSection.DOWNLOADS -> listOf(
            MAX_PARALLEL_DOWNLOADS, DOWNLOAD_ONLY_ON_WIFI, DELETE_WATCHED_DOWNLOADS, AUTO_DOWNLOAD_NEW_EPISODES,
            DOWNLOAD_FOLDER,
        )
        SettingsSection.NETWORK -> listOf(DNS_PROVIDER, USER_AGENT, VERBOSE_NETWORK_LOG)
    }
}

fun AppPreferences.posterSizeFor(isTv: Boolean): PosterSizeOption = posterSize ?: PosterSizeOption.defaultFor(isTv)

class SettingsRepository(private val store: DataStore<Preferences>) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    val preferences: StateFlow<AppPreferences> = store.data
        .map { it.toAppPreferences() }
        .stateIn(scope, SharingStarted.Eagerly, runBlockingCompat { store.data.first().toAppPreferences() })

    fun setDynamicColor(enabled: Boolean) = edit { it[Keys.DYNAMIC_COLOR] = enabled }
    fun setDarkMode(option: DarkModeOption) = edit { it[Keys.DARK_MODE] = option.name }
    fun setPureBlack(enabled: Boolean) = edit { it[Keys.PURE_BLACK] = enabled }
    fun setExpressiveAvatars(enabled: Boolean) = edit { it[Keys.EXPRESSIVE_AVATARS] = enabled }
    fun setAnimeRating(option: AnimeRatingOption) = edit { it[Keys.ANIME_RATING] = option.name }
    fun setContentLayout(option: ContentLayoutOption) = edit { it[Keys.CONTENT_LAYOUT] = option.name }
    fun setConfirmExit(enabled: Boolean) = edit { it[Keys.CONFIRM_EXIT] = enabled }
    fun setPosterSize(option: PosterSizeOption) = edit { it[Keys.POSTER_SIZE] = option.name }
    fun setPrimaryColor(option: PrimaryColorOption) = edit { it[Keys.PRIMARY_COLOR] = option.name }

    fun setCustomPrimaryColor(argb: Long) = edit {
        it[Keys.PRIMARY_COLOR_CUSTOM] = argb or 0xFF000000
        it[Keys.PRIMARY_COLOR] = PrimaryColorOption.CUSTOM.name
    }
    fun setAppLocale(option: AppLocaleOption) = edit { it[Keys.APP_LOCALE] = option.name }
    fun setDnsProvider(option: DnsProviderOption) = edit { it[Keys.DNS_PROVIDER] = option.name }
    fun setMaxParallelDownloads(count: Int) = edit { it[Keys.MAX_PARALLEL_DOWNLOADS] = count }
    fun setResizeMode(option: ResizeModeOption) = edit { it[Keys.RESIZE_MODE] = option.name }
    fun setPlaybackSpeed(speed: Float) = edit { it[Keys.PLAYBACK_SPEED] = speed }
    fun setUseExternalPlayer(enabled: Boolean) = edit { it[Keys.USE_EXTERNAL_PLAYER] = enabled }
    fun setSubtitleStyle(style: SubtitleStyle) = edit {
        it[Keys.SUBTITLE_SCALE] = style.scalePercent.coerceIn(SubtitleStyle.MIN_SCALE, SubtitleStyle.MAX_SCALE)
        it[Keys.SUBTITLE_COLOR] = style.color.name
        it[Keys.SUBTITLE_EDGE] = style.edge.name
        it[Keys.SUBTITLE_BACKGROUND] = style.background.name
        it[Keys.SUBTITLE_BOLD] = style.bold
        it.remove(Keys.SUBTITLE_SIZE)
    }

    fun setPreferredAudioLanguage(code: String?) = edit { it.setOrRemove(Keys.PREFERRED_AUDIO_LANGUAGE, code) }
    fun setPreferredSubtitleLanguage(code: String?) = edit { it.setOrRemove(Keys.PREFERRED_SUBTITLE_LANGUAGE, code) }
    fun setExternalPlayer(id: String?) = edit { it.setOrRemove(Keys.EXTERNAL_PLAYER, id) }
    fun setBufferSize(option: BufferSizeOption) = edit { it[Keys.BUFFER_SIZE] = option.name }
    fun setPreferSoftwareDecoding(enabled: Boolean) = edit { it[Keys.PREFER_SOFTWARE_DECODING] = enabled }
    fun setAutoplayNext(enabled: Boolean) = edit { it[Keys.AUTOPLAY_NEXT] = enabled }
    fun setPictureInPicture(enabled: Boolean) = edit { it[Keys.PICTURE_IN_PICTURE] = enabled }
    fun setPlayerGestures(enabled: Boolean) = edit { it[Keys.PLAYER_GESTURES] = enabled }
    fun setSwipeSeek(enabled: Boolean) = edit { it[Keys.SWIPE_SEEK] = enabled }
    fun setLongPressSpeedUp(enabled: Boolean) = edit { it[Keys.LONG_PRESS_SPEED_UP] = enabled }
    fun setDoubleTapSeek(enabled: Boolean) = edit { it[Keys.DOUBLE_TAP_SEEK] = enabled }
    fun setSeekSeconds(seconds: Int) = edit { it[Keys.SEEK_SECONDS] = seconds }
    fun setAniListAutoProgress(enabled: Boolean) = edit { it[Keys.ANILIST_AUTO_PROGRESS] = enabled }

    fun setMyAnimeListAutoProgress(enabled: Boolean) = edit { it[Keys.MYANIMELIST_AUTO_PROGRESS] = enabled }

    fun setKitsuAutoProgress(enabled: Boolean) = edit { it[Keys.KITSU_AUTO_PROGRESS] = enabled }

    fun setSimklAutoProgress(enabled: Boolean) = edit { it[Keys.SIMKL_AUTO_PROGRESS] = enabled }
    fun setAniSkipAuto(enabled: Boolean) = edit { it[Keys.ANISKIP_AUTO] = enabled }

    fun setHomeProviderFilter(providerId: String?) = edit {
        if (providerId == null) it.remove(Keys.HOME_PROVIDER_FILTER) else it[Keys.HOME_PROVIDER_FILTER] = providerId
    }

    fun setSearchSuggestions(enabled: Boolean) = edit { it[Keys.SEARCH_SUGGESTIONS] = enabled }
    fun setSearchResultsView(option: SearchResultsViewOption) = edit { it[Keys.SEARCH_RESULTS_VIEW] = option.name }
    fun setSearchShowRecentItems(enabled: Boolean) = edit { it[Keys.SEARCH_SHOW_RECENT_ITEMS] = enabled }

    fun setSearchFilters(providerIds: Set<String>, type: String?) = edit {
        it[Keys.SEARCH_PROVIDER_IDS] = providerIds
        if (type == null) it.remove(Keys.SEARCH_TYPE) else it[Keys.SEARCH_TYPE] = type
    }

    fun setSearchType(type: String?) = edit {
        if (type == null) it.remove(Keys.SEARCH_TYPE) else it[Keys.SEARCH_TYPE] = type
    }

    suspend fun exportBackupEntries(): List<SettingsBackupEntry> = store.data.first().toBackupEntries()

    suspend fun importBackupEntries(entries: List<SettingsBackupEntry>) {
        store.edit { it.applyBackupEntries(entries) }
    }
    fun setPluginAutoUpdate(enabled: Boolean) = edit { it[Keys.PLUGIN_AUTO_UPDATE] = enabled }
    fun setLibraryLayout(option: ContentLayoutOption) = edit { it[Keys.LIBRARY_LAYOUT] = option.name }

    fun setLibrarySort(option: LibrarySortOption) = edit { it[Keys.LIBRARY_SORT] = option.name }
    fun setEpisodeUpdateCheck(enabled: Boolean) = edit { it[Keys.EPISODE_UPDATE_CHECK] = enabled }
    fun setIncognito(enabled: Boolean) = edit { it[Keys.INCOGNITO] = enabled }
    fun setPlayerVolume(volume: Float) = edit { it[Keys.PLAYER_VOLUME] = volume.coerceIn(0f, MAX_PLAYER_VOLUME) }
    fun setAppUpdateCheck(enabled: Boolean) = edit { it[Keys.APP_UPDATE_CHECK] = enabled }
    fun setBackgroundPlayback(enabled: Boolean) = edit { it[Keys.BACKGROUND_PLAYBACK] = enabled }
    fun setCloseToTray(enabled: Boolean) = edit { it[Keys.CLOSE_TO_TRAY] = enabled }
    fun setWatchedPercent(percent: Int) = edit { it[Keys.WATCHED_PERCENT] = percent.coerceIn(MIN_WATCHED_PERCENT, 100) }
    fun setDownloadOnlyOnWifi(enabled: Boolean) = edit { it[Keys.DOWNLOAD_ONLY_ON_WIFI] = enabled }
    fun setDeleteWatchedDownloads(enabled: Boolean) = edit { it[Keys.DELETE_WATCHED_DOWNLOADS] = enabled }
    fun setAutoDownloadNewEpisodes(enabled: Boolean) = edit { it[Keys.AUTO_DOWNLOAD_NEW_EPISODES] = enabled }
    fun setDownloadFolder(folder: String?) = edit { it.setOrRemove(Keys.DOWNLOAD_FOLDER, folder) }
    fun setUserAgent(userAgent: String?) = edit { it.setOrRemove(Keys.USER_AGENT, userAgent?.trim()?.ifEmpty { null }) }
    fun setVerboseNetworkLog(enabled: Boolean) = edit { it[Keys.VERBOSE_NETWORK_LOG] = enabled }

    fun resetSection(section: SettingsSection) = edit { prefs -> Keys.of(section).forEach { prefs.remove(it) } }

    suspend fun updateHomeLayout(providerId: String, change: (String?) -> String?) {
        store.edit { it.setOrRemove(Keys.homeLayout(providerId), change(it[Keys.homeLayout(providerId)])) }
    }

    suspend fun updateHiddenHomeRows(change: (Set<String>) -> Set<String>) {
        store.edit { it[Keys.HIDDEN_HOME_ROWS] = change(it[Keys.HIDDEN_HOME_ROWS].orEmpty()) }
    }

    private fun edit(block: (MutablePreferences) -> Unit) {
        scope.launch { store.edit(block) }
    }
}

private fun MutablePreferences.setOrRemove(key: Preferences.Key<String>, value: String?) {
    if (value == null) remove(key) else this[key] = value
}

private fun legacySubtitleScale(size: String?): Int = when (size) {
    "SMALL" -> 80
    "LARGE" -> 130
    else -> SubtitleStyle.DEFAULT_SCALE
}

private inline fun <reified T : Enum<T>> Preferences.enum(key: Preferences.Key<String>, default: T): T =
    this[key]?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default

private fun Preferences.toAppPreferences() = AppPreferences(
    useDynamicColor = this[Keys.DYNAMIC_COLOR] ?: false,
    darkMode = enum(Keys.DARK_MODE, DarkModeOption.SYSTEM),
    usePureBlack = this[Keys.PURE_BLACK] ?: false,
    expressiveAvatars = this[Keys.EXPRESSIVE_AVATARS] ?: true,
    animeRating = enum(Keys.ANIME_RATING, AnimeRatingOption.ANILIST),
    contentLayout = enum(Keys.CONTENT_LAYOUT, ContentLayoutOption.GRID),
    confirmExit = this[Keys.CONFIRM_EXIT] ?: false,
    posterSize = this[Keys.POSTER_SIZE]?.let { runCatching { enumValueOf<PosterSizeOption>(it) }.getOrNull() },
    primaryColor = enum(Keys.PRIMARY_COLOR, PrimaryColorOption.GOLD),
    customPrimaryColor = (this[Keys.PRIMARY_COLOR_CUSTOM] ?: PrimaryColorOption.GOLD.argb) or 0xFF000000,
    appLocale = enum(Keys.APP_LOCALE, AppLocaleOption.SYSTEM),
    dnsProvider = enum(Keys.DNS_PROVIDER, DnsProviderOption.SYSTEM),
    maxParallelDownloads = this[Keys.MAX_PARALLEL_DOWNLOADS] ?: 2,
    resizeMode = enum(Keys.RESIZE_MODE, ResizeModeOption.FIT),
    playbackSpeed = this[Keys.PLAYBACK_SPEED] ?: 1f,
    useExternalPlayer = this[Keys.USE_EXTERNAL_PLAYER] ?: false,
    subtitleStyle = SubtitleStyle(
        scalePercent = (this[Keys.SUBTITLE_SCALE] ?: legacySubtitleScale(this[Keys.SUBTITLE_SIZE]))
            .coerceIn(SubtitleStyle.MIN_SCALE, SubtitleStyle.MAX_SCALE),
        color = enum(Keys.SUBTITLE_COLOR, SubtitleColorOption.WHITE),
        edge = enum(Keys.SUBTITLE_EDGE, SubtitleEdgeOption.OUTLINE),
        background = enum(Keys.SUBTITLE_BACKGROUND, SubtitleBackgroundOption.NONE),
        bold = this[Keys.SUBTITLE_BOLD] ?: false,
    ),
    preferredAudioLanguage = this[Keys.PREFERRED_AUDIO_LANGUAGE],
    preferredSubtitleLanguage = this[Keys.PREFERRED_SUBTITLE_LANGUAGE],
    externalPlayer = this[Keys.EXTERNAL_PLAYER],
    bufferSize = enum(Keys.BUFFER_SIZE, BufferSizeOption.MEDIUM),
    preferSoftwareDecoding = this[Keys.PREFER_SOFTWARE_DECODING] ?: false,
    autoplayNext = this[Keys.AUTOPLAY_NEXT] ?: true,
    pictureInPicture = this[Keys.PICTURE_IN_PICTURE] ?: true,
    playerGestures = this[Keys.PLAYER_GESTURES] ?: true,
    swipeSeek = this[Keys.SWIPE_SEEK] ?: this[Keys.PLAYER_GESTURES] ?: true,
    longPressSpeedUp = this[Keys.LONG_PRESS_SPEED_UP] ?: true,
    doubleTapSeek = this[Keys.DOUBLE_TAP_SEEK] ?: true,
    seekSeconds = this[Keys.SEEK_SECONDS] ?: 10,
    aniListAutoProgress = this[Keys.ANILIST_AUTO_PROGRESS] ?: true,
    myAnimeListAutoProgress = this[Keys.MYANIMELIST_AUTO_PROGRESS] ?: true,
    kitsuAutoProgress = this[Keys.KITSU_AUTO_PROGRESS] ?: true,
    simklAutoProgress = this[Keys.SIMKL_AUTO_PROGRESS] ?: true,
    aniSkipAuto = this[Keys.ANISKIP_AUTO] ?: false,
    homeProviderFilter = this[Keys.HOME_PROVIDER_FILTER],
    homeLayouts = asMap().entries
        .filter { (key, value) -> key.name.startsWith(Keys.HOME_LAYOUT_PREFIX) && value is String }
        .associate { (key, value) -> key.name.removePrefix(Keys.HOME_LAYOUT_PREFIX) to value as String },
    hiddenHomeRows = this[Keys.HIDDEN_HOME_ROWS] ?: emptySet(),
    searchSuggestions = this[Keys.SEARCH_SUGGESTIONS] ?: true,
    searchResultsView = enum(Keys.SEARCH_RESULTS_VIEW, SearchResultsViewOption.BY_PROVIDER),
    searchShowRecentItems = this[Keys.SEARCH_SHOW_RECENT_ITEMS] ?: true,
    searchProviderIds = this[Keys.SEARCH_PROVIDER_IDS] ?: emptySet(),
    searchType = this[Keys.SEARCH_TYPE],
    pluginAutoUpdate = this[Keys.PLUGIN_AUTO_UPDATE] ?: true,
    librarySort = enum(Keys.LIBRARY_SORT, LibrarySortOption.RECENTLY_ADDED),
    libraryLayout = enum(Keys.LIBRARY_LAYOUT, enum(Keys.CONTENT_LAYOUT, ContentLayoutOption.GRID)),
    episodeUpdateCheck = this[Keys.EPISODE_UPDATE_CHECK] ?: true,
    incognito = this[Keys.INCOGNITO] ?: false,
    playerVolume = (this[Keys.PLAYER_VOLUME] ?: 1f).coerceIn(0f, MAX_PLAYER_VOLUME),
    appUpdateCheck = this[Keys.APP_UPDATE_CHECK] ?: true,
    backgroundPlayback = this[Keys.BACKGROUND_PLAYBACK] ?: true,
    closeToTray = this[Keys.CLOSE_TO_TRAY] ?: true,
    watchedPercent = (this[Keys.WATCHED_PERCENT] ?: DEFAULT_WATCHED_PERCENT).coerceIn(MIN_WATCHED_PERCENT, 100),
    downloadOnlyOnWifi = this[Keys.DOWNLOAD_ONLY_ON_WIFI] ?: false,
    deleteWatchedDownloads = this[Keys.DELETE_WATCHED_DOWNLOADS] ?: false,
    autoDownloadNewEpisodes = this[Keys.AUTO_DOWNLOAD_NEW_EPISODES] ?: false,
    downloadFolder = this[Keys.DOWNLOAD_FOLDER],
    userAgent = this[Keys.USER_AGENT],
    verboseNetworkLog = this[Keys.VERBOSE_NETWORK_LOG] ?: false,
)
