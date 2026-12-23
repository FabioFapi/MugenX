package com.rix.mugenx.core.data.apkext

/**
 * An extension's description, which often carries what the format has no field for as lines of
 * "Name: value" before or after the synopsis ("Stagione: Autunno 2023", "Voto: ★8.97/10 (153)").
 */
internal class ApkDescription(
    val synopsis: String?,
    val year: Int?,
    val score: Double?,
    val version: String?,
)

private val INFO_LINE = Regex("""^\**([\p{L} ]{2,24})\**:\**\s*(.{0,80})$""")
private val SYNOPSIS_LINE = Regex("""^\**(descrizione|description|synopsis|sinopsis|sinopse|trama|résumé|beschreibung)\**:\**\s*""", RegexOption.IGNORE_CASE)
private val YEAR = Regex("""\b(19[5-9]\d|20\d\d)\b""")
private val STAR_SCORE = Regex("""★\s*(\d{1,2}(?:[.,]\d+)?)""")
private val YEAR_NAMES = listOf("stagione", "season", "uscita", "year", "anno", "año", "ano", "année", "jahr", "aired", "release", "premiered")
private val LANGUAGE_NAMES = listOf("lingua", "language", "audio", "idioma", "langue", "sprache")

internal fun readDescription(text: String?): ApkDescription {
    val lines = text.orEmpty().lines().map { it.trim() }
    val info = lines.mapNotNull { line -> INFO_LINE.find(line)?.takeIf { SYNOPSIS_LINE.find(line) == null }?.let { line to (it.groupValues[1].trim().lowercase() to it.groupValues[2]) } }
    val infoLines = info.map { it.first }.toSet()
    fun isInfo(line: String) = line.isEmpty() || line in infoLines
    val synopsis = lines.dropWhile(::isInfo).dropLastWhile(::isInfo).joinToString("\n").replace(SYNOPSIS_LINE, "").trim()
    val values = info.map { it.second }
    return ApkDescription(
        synopsis = synopsis.ifEmpty { null },
        year = values.filter { (name, _) -> YEAR_NAMES.any { it in name } }.firstNotNullOfOrNull { YEAR.find(it.second)?.value?.toInt() },
        score = values.firstNotNullOfOrNull { STAR_SCORE.find(it.second)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() }?.takeIf { it > 0 && it <= 10 },
        version = values.firstOrNull { (name, _) -> LANGUAGE_NAMES.any { it in name } }?.let { versionOf(it.second) },
    )
}

internal fun episodeName(name: String, number: Int): String? {
    val numbered = Regex(
        """^(?:(?:season|stagione|staffel|saison|temporada|s)\s*\d+\s*)?(?:episode|episodio|épisode|episódio|ep|folge|cap[ií]tulo|b[öo]l[üu]m)[.:#\s]*0*$number(?!\d|\.\d)\s*[:\-–·]?\s*""",
        RegexOption.IGNORE_CASE,
    )
    return numbered.replaceFirst(name.trim(), "").trim().ifEmpty { null }
}
