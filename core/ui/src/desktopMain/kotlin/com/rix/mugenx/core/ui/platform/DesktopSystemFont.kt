package com.rix.mugenx.core.ui.platform

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.platform.SystemFont
import com.rix.mugenx.core.common.AppLog
import java.io.File
import java.util.concurrent.TimeUnit
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle as SkFontStyle

/**
 * Finds the UI font of the desktop OS:
 * - macOS: San Francisco. It cannot be looked up by name (CoreText hands out Times for
 *   ".AppleSystemUIFont"), so the variable font file is loaded and each weight is an instance of
 *   its wght axis.
 * - Windows: Segoe UI Variable (Windows 11), else Segoe UI.
 * - Linux: the font chosen in the desktop settings (GNOME, KDE), else fontconfig's sans-serif.
 * Returns null when nothing is found, so Compose keeps its default.
 */
@OptIn(ExperimentalTextApi::class)
internal object DesktopSystemFont {
    private const val TAG = "SystemFont"

    private val weights = listOf(
        FontWeight.Thin, FontWeight.ExtraLight, FontWeight.Light, FontWeight.Normal, FontWeight.Medium,
        FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold, FontWeight.Black,
    )

    fun resolve(): FontFamily? = runCatching {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        when {
            "mac" in os || "darwin" in os -> macFamily()
            "win" in os -> namedFamily(listOf("Segoe UI Variable Text", "Segoe UI"))
            else -> namedFamily(linuxFontNames())
        }
    }.onFailure { AppLog.w(TAG, "System font lookup failed", it) }.getOrNull()

    private fun macFamily(): FontFamily? {
        val upright = File("/System/Library/Fonts/SFNS.ttf").takeIf { it.isFile }
            ?: return namedFamily(listOf("SF Pro Text", "SF Pro", "Helvetica Neue"))
        val italic = File("/System/Library/Fonts/SFNSItalic.ttf").takeIf { it.isFile }
        val fonts = weights.flatMap { weight ->
            listOfNotNull(
                variableFont(upright, weight, FontStyle.Normal),
                italic?.let { variableFont(it, weight, FontStyle.Italic) },
            )
        }
        return FontFamily(fonts)
    }

    private fun variableFont(file: File, weight: FontWeight, style: FontStyle): Font =
        Font(file, weight, style, FontVariation.Settings(FontVariation.weight(weight.weight)))

    private fun namedFamily(names: List<String>): FontFamily? {
        val name = names.firstOrNull(::isInstalled) ?: return null
        val fonts = weights.flatMap { weight ->
            listOf(SystemFont(name, weight, FontStyle.Normal), SystemFont(name, weight, FontStyle.Italic))
        }
        return FontFamily(fonts)
    }

    private fun isInstalled(name: String): Boolean {
        val typeface = FontMgr.default.matchFamilyStyle(name, SkFontStyle.NORMAL) ?: return false
        return typeface.familyName.equals(name, ignoreCase = true)
    }

    private fun linuxFontNames(): List<String> = listOfNotNull(
        command("gsettings", "get", "org.gnome.desktop.interface", "font-name")
            ?.trim('\'', '"', ' ')
            ?.let(::stripFontSize),
        kdeFontName(),
        command("fc-match", "-f", "%{family[0]}", "sans-serif"),
    ).filter { it.isNotBlank() }.distinct()

    private fun stripFontSize(value: String): String =
        value.replace(Regex("""\s+\d+(\.\d+)?$"""), "")
            .replace(Regex("""\s+(Bold|Italic|Oblique|Regular|Medium|Light)$""", RegexOption.IGNORE_CASE), "")

    private fun kdeFontName(): String? {
        if (System.getenv("XDG_CURRENT_DESKTOP")?.contains("KDE", ignoreCase = true) != true) return null
        val file = File(System.getProperty("user.home"), ".config/kdeglobals").takeIf { it.isFile } ?: return null
        var inGeneral = false
        for (line in file.readLines()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("[")) inGeneral = trimmed == "[General]"
            else if (inGeneral && trimmed.startsWith("font=")) return trimmed.removePrefix("font=").substringBefore(',')
        }
        return null
    }

    private fun command(vararg args: String): String? = runCatching {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        if (!process.waitFor(2, TimeUnit.SECONDS)) {
            process.destroy()
            return null
        }
        if (process.exitValue() != 0) return null
        process.inputStream.bufferedReader().readText().trim().ifBlank { null }
    }.getOrNull()
}
