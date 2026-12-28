package com.rix.mugenx.feature.settings.about

/**
 * A text of the app written in simple Markdown (the changelog, the privacy policy), split in the
 * sections the About pages show: "## " starts one, "- " is a list item, the "# " title is left out
 * because the page has its own.
 */
internal data class DocumentSection(val title: String?, val lines: List<DocumentLine>)

internal data class DocumentLine(val text: String, val bullet: Boolean)

internal fun parseDocument(text: String): List<DocumentSection> {
    val sections = mutableListOf<DocumentSection>()
    var title: String? = null
    var lines = mutableListOf<DocumentLine>()
    fun close() {
        if (title != null || lines.isNotEmpty()) sections += DocumentSection(title, lines)
        lines = mutableListOf()
    }
    text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("# ") }.forEach { line ->
        when {
            line.startsWith("## ") -> {
                close()
                title = line.removePrefix("## ").trim()
            }
            line.startsWith("- ") -> lines += DocumentLine(line.removePrefix("- ").trim(), bullet = true)
            else -> lines += DocumentLine(line, bullet = false)
        }
    }
    close()
    return sections
}

internal fun privacyPolicyFile(localeTag: String): String {
    val language = localeTag.substringBefore('-').substringBefore('_').lowercase()
    return "files/privacy/${if (language in PRIVACY_LANGUAGES) language else "en"}.md"
}

internal const val CHANGELOG_FILE = "files/CHANGELOG.md"

internal val PRIVACY_LANGUAGES = setOf("en", "it", "de", "es", "fr")
