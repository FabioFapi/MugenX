package com.rix.mugenx.core.data.apkext

import com.rix.mugenx.core.model.MediaItem

/**
 * The language versions (subtitled, dubbed) of what an APK extension lists. The extension format
 * has no field for them, so each extension writes them where it can:
 *  - in the episode's scanlator, for the site's players that have several ("ITA, JPN");
 *  - in the title, when the site has a page per version ("Naruto (ITA)", "Naruto Ger Dub");
 *  - in the name of each video ("(Deutscher Sub) Server", "SUB ServerE", "1080p - ITA").
 *
 * They are read here into the labels the app uses for the versions of a title: "SUB" for the
 * original audio with the subtitles of the site, the language for a dub ("ITA", "GER", "LAT"…),
 * "DUB" when a site does not say which.
 */
internal const val VERSION_SUB = "SUB"

private const val VERSION_DUB = "DUB"

internal val VERSION_NAMES: Map<String, String> = buildMap {
    fun names(label: String, vararg names: String) = names.forEach { put(it, label) }
    names(
        VERSION_SUB,
        "sub", "subs", "subbed", "subtitled", "subbato", "sottotitolato", "sub ita", "subita", "ger sub", "deutscher sub",
        "vostfr", "vost", "sub español", "sub esp", "subtitulado", "legendado", "jpn", "jap", "japanese", "giapponese",
        "japonés", "japones", "japonais", "japanisch", "chn", "chinese", "cinese", "kor", "korean", "coreano",
    )
    names("ITA", "ita", "italian", "italiano", "dub ita", "ita dub", "doppiato", "doppiato ita")
    names("GER", "ger dub", "deutscher dub", "ger", "german", "deutsch")
    names("VF", "vf", "vf1", "vf2", "french", "français", "francais", "truefrench")
    names("LAT", "lat", "latino", "español latino", "audio latino")
    names("ESP", "castellano", "español", "esp")
    names("ENG", "eng", "english", "inglese", "eng dub", "english dub", "englischer dub")
    names("SUB ENG", "eng sub", "english sub", "englischer sub", "sub eng")
    names(VERSION_DUB, "dub", "dubbed", "dublado", "doblado")
}

internal fun versionOf(text: String?): String? =
    text?.lowercase()?.replace(Regex("""[-_.\s]+"""), " ")?.trim()?.let(VERSION_NAMES::get)

internal fun versionsOfEpisode(scanlator: String?): List<String> {
    val parts = scanlator?.split(',', '/', '|', '&', '+')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    val versions = parts.map { versionOf(it) ?: return emptyList() }
    return versions.distinct()
}

private val BRACKETS = Regex("""[(\[]([^)\]]*)[)\]]""")

internal fun versionOfVideo(title: String): String? {
    val parts = BRACKETS.findAll(title).map { it.groupValues[1] } + title.split(" - ", " · ", ":").asSequence()
    val words = BRACKETS.replace(title, " ").trim().split(' ')
    return (parts + listOfNotNull(words.firstOrNull(), words.lastOrNull(), words.takeLast(2).joinToString(" ")))
        .firstNotNullOfOrNull(::versionOf)
}

private val VIDEO_NOISE = Regex("""\b\d{3,4}p\b|\(\d+x\d+\)|\b[\d.,]+\s*[kKmM]bps\b""")

internal fun videoLabel(title: String, chosen: String?): String? {
    val version = versionOfVideo(title)
    val server = VIDEO_NOISE.replace(title, " ")
        .replace(BRACKETS) { if (versionOf(it.groupValues[1]) != null) " " else it.value }
        .split(" - ", " · ")
        .map { part -> part.trim().split(Regex("\\s+")).filter { it.isNotEmpty() && it != "-" && versionOf(it) == null }.joinToString(" ") }
        .filter { it.isNotBlank() && versionOf(it) == null }
        .joinToString(" - ")
    return listOfNotNull(version.takeIf { it != chosen }, server.ifBlank { null }).joinToString(" · ").ifBlank { null }
}

internal data class VersionedTitle(val name: String, val version: String?)

private val TITLE_TAG = Regex("""^(.+?)\s*(?:[(\[]([^)\]]+)[)\]]|\b(Ger (?:Sub|Dub)|(?:SUB|Sub) (?:ITA|Ita)|VOSTFR|VF|FRENCH|Latino|Castellano|Dublado|Legendado))\s*$""")

internal fun versionedTitle(title: String): VersionedTitle {
    val match = TITLE_TAG.find(title.trim()) ?: return VersionedTitle(title, null)
    val version = versionOf(match.groupValues[2].ifEmpty { match.groupValues[3] }) ?: return VersionedTitle(title, null)
    return VersionedTitle(match.groupValues[1].trim().trimEnd('-', '–', ':').trim(), version)
}

internal fun sameName(a: String, b: String): Boolean = nameKey(a) == nameKey(b)

private fun nameKey(name: String) = name.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { name }

internal val VersionOrder: Comparator<String> = compareBy({ it != VERSION_SUB }, { it })

internal fun mergeVersions(items: List<MediaItem>, onlyDubsNamed: Boolean): List<MediaItem> {
    val titles = items.map { it to versionedTitle(it.title) }
    return titles.groupBy { (_, title) -> nameKey(title.name) }.values.flatMap { group ->
        fun labelled(item: MediaItem, name: String, versions: List<String>) =
            item.copy(title = name, badges = item.badges + versions.sortedWith(VersionOrder))
        fun VersionedTitle.label() = version ?: VERSION_SUB.takeIf { onlyDubsNamed }
        val versions = group.map { (_, title) -> title.label() }
        if (group.size == 1 || versions.distinct().size != group.size || versions.any { it == null }) {
            group.map { (item, title) -> labelled(item, title.name, listOfNotNull(title.label())) }
        } else {
            val (item, title) = group.minWith(compareBy(VersionOrder) { it.second.label()!! })
            listOf(labelled(item, title.name, versions.filterNotNull()))
        }
    }
}
