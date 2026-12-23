package com.rix.mugenx.core.player

/**
 * Turns the languages sources give their tracks ("en", "eng", "en-US", "English", "Italiano",
 * "English (CC)", "日本語") into ISO 639-1 codes, so they can be compared with the languages chosen
 * in the settings. Unknown languages give null.
 */
object LanguageCodes {

    fun normalize(raw: String?): String? {
        val text = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        lookup(text)?.let { return it }
        lookup(text.substringBefore('-').substringBefore('_'))?.let { return it }
        return text.split(NonLetters).firstNotNullOfOrNull { Aliases[it] }
    }

    private fun lookup(word: String): String? = when {
        word.length == 2 && word in Iso1 -> word
        else -> Aliases[word]
    }

    private val NonLetters = Regex("[^\\p{L}]+")

    private val Iso1 = setOf(
        "ja", "en", "it", "es", "fr", "de", "pt", "ru", "ar", "ko", "zh", "hi", "tr", "pl", "nl", "sv", "id", "vi", "th",
        "uk", "cs", "el", "he", "ro", "hu", "fi", "da", "nb", "ms", "fa",
    )

    private val Aliases: Map<String, String> = buildMap {
        fun add(code: String, vararg names: String) = names.forEach { put(it, code) }
        add("ja", "jpn", "japanese", "giapponese", "japonais", "japanisch", "japonés", "japones", "日本語")
        add("en", "eng", "english", "inglese", "anglais", "englisch", "inglés", "ingles")
        add("it", "ita", "italian", "italiano", "italien", "italienisch")
        add("es", "spa", "spanish", "español", "espanol", "spagnolo", "espagnol", "spanisch", "castellano", "latino")
        add("fr", "fre", "fra", "french", "français", "francais", "francese", "französisch", "francés", "frances")
        add("de", "ger", "deu", "german", "deutsch", "tedesco", "allemand", "alemán", "aleman")
        add("pt", "por", "portuguese", "português", "portugues", "portoghese", "portugais", "portugiesisch", "brazilian")
        add("ru", "rus", "russian", "русский", "russo", "russe", "russisch", "ruso")
        add("ar", "ara", "arabic", "العربية", "arabo", "arabe", "arabisch", "árabe")
        add("ko", "kor", "korean", "한국어", "coreano", "coréen", "koreanisch")
        add("zh", "chi", "zho", "chinese", "中文", "cinese", "chinois", "chinesisch", "chino", "mandarin")
        add("hi", "hin", "hindi")
        add("tr", "tur", "turkish", "türkçe", "turco", "turc", "türkisch")
        add("pl", "pol", "polish", "polski", "polacco", "polonais", "polnisch")
        add("nl", "dut", "nld", "dutch", "nederlands", "olandese")
        add("id", "ind", "indonesian", "indonesia", "indonesiano")
        add("vi", "vie", "vietnamese", "tiếng việt", "vietnamita")
        add("th", "tha", "thai", "ไทย", "tailandese")
        add("uk", "ukr", "ukrainian", "українська", "ucraino")
    }
}
