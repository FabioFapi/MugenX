package com.rix.mugenx.core.data.reviews

/**
 * Review text as plain text. TMDB reviews come in Markdown with some HTML; AniList reviews use
 * Markdown plus their own tags: ~~~centered~~~, ~!spoiler!~, img(url), youtube(id), webm(url),
 * often inside quotes ("> ") and headings.
 */
object ReviewText {
    const val SPOILER = "[spoiler]"

    private val SPOILERS = Regex("""~!.*?!~""", RegexOption.DOT_MATCHES_ALL)
    private val MEDIA = Regex("""(?:img|image)\s*\d*%?\s*\([^)]*\)|(?:youtube|webm)\s*\([^)]*\)""", RegexOption.IGNORE_CASE)
    private val BREAK = Regex("""<br\s*/?>|</p>|</h\d>|<hr\s*/?>""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("""<[^>]+>""")
    private val IMAGE_LINK = Regex("""!\[[^\]]*]\([^)]*\)""")
    private val LINK = Regex("""\[([^\]]+)]\([^)]+\)""")
    private val EMPHASIS = Regex("""(\*\*|__|\*|_)(\S(?:.*?\S)?)\1""")
    private val STRIKE = Regex("""~~(?!~)(.+?)~~""")
    private val QUOTE = Regex("""^\s*(?:>\s*)+""", RegexOption.MULTILINE)
    private val HEADING = Regex("""^\s*#{1,6}\s*""", RegexOption.MULTILINE)
    private val RULE = Regex("""^\s*([-*_=~])\1{2,}\s*$""", RegexOption.MULTILINE)
    private val BLANK_LINES = Regex("""\n{3,}""")
    private val ENTITIES = mapOf(
        "&amp;" to "&", "&quot;" to "\"", "&#39;" to "'", "&apos;" to "'", "&lt;" to "<", "&gt;" to ">", "&nbsp;" to " ",
    )

    fun clean(raw: String): String {
        var text = raw.replace("\r\n", "\n").replace('\r', '\n')
        text = SPOILERS.replace(text, SPOILER)
        text = MEDIA.replace(text, "")
        text = BREAK.replace(text, "\n")
        text = TAG.replace(text, "")
        text = text.replace("~~~", "")
        text = IMAGE_LINK.replace(text, "")
        text = LINK.replace(text) { it.groupValues[1] }
        text = RULE.replace(text, "")
        text = QUOTE.replace(text, "")
        text = HEADING.replace(text, "")
        repeat(3) { text = EMPHASIS.replace(text) { m -> m.groupValues[2] } }
        text = STRIKE.replace(text) { it.groupValues[1] }
        ENTITIES.forEach { (entity, char) -> text = text.replace(entity, char) }
        text = text.lines().joinToString("\n") { it.trim() }
        return BLANK_LINES.replace(text, "\n\n").trim()
    }
}
