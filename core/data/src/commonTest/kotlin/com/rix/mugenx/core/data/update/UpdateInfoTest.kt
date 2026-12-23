package com.rix.mugenx.core.data.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateInfoTest {
    private val sha = "a".repeat(64)
    private val shaWin = "b".repeat(64)

    private val json = """
        {"versionCode": 3, "versionName": "0.3.0", "changelog": " notes ",
         "apk": "mugenx.apk", "sha256": "$sha", "size": 10,
         "packages": {
           "android": {"file": "mugenx.apk", "sha256": "$sha", "size": 10},
           "windows-msi": {"file": "mugenx-windows.msi", "sha256": "${shaWin.uppercase()}", "size": 20},
           "linux-tar": {"file": "../evil.tar.gz", "sha256": "$sha", "size": 30}
         }}
    """.trimIndent()

    @Test
    fun scegliIlPacchettoDellaPiattaforma() {
        val win = UpdateInfo.parse(json, "windows-msi")!!
        assertEquals("mugenx-windows.msi", win.file)
        assertEquals(shaWin, win.sha256)
        assertEquals(20, win.size)
        assertEquals(3, win.versionCode)
        assertEquals("notes", win.changelog)
        assertEquals("mugenx.apk", UpdateInfo.parse(json, UpdateInfo.ANDROID)!!.file)
    }

    @Test
    fun piuNuovaPerCodiceOPerNome() {
        val info = UpdateInfo.parse(json)!!
        assertTrue(info.isNewerThan(2, "0.2.0"))
        assertFalse(info.isNewerThan(3, "0.3.0"))
        assertTrue(info.isNewerThan(3, "0.2.9"))
        assertTrue(info.copy(versionName = "0.10.0").isNewerThan(3, "0.9.1"))
        assertFalse(info.copy(versionName = "0.3").isNewerThan(3, "0.3.0"))
        assertFalse(info.copy(versionName = "9.0.0").isNewerThan(4, "0.4.0"))
    }

    @Test
    fun formatoVecchioSoloAndroid() {
        val old = """{"versionCode": 2, "versionName": "0.2.0", "apk": "mugenx.apk", "sha256": "$sha", "size": 5}"""
        assertEquals("mugenx.apk", UpdateInfo.parse(old)!!.file)
        assertNull(UpdateInfo.parse(old, "macos-dmg"))
    }

    @Test
    fun rifiutaPacchettiMancantiONonValidi() {
        assertNull(UpdateInfo.parse(json, "macos-dmg"))
        assertNull(UpdateInfo.parse(json, "linux-tar"))
        assertNull(UpdateInfo.parse("""{"versionCode": 0, "apk": "a.apk", "sha256": "$sha"}"""))
        assertNull(UpdateInfo.parse("not json"))
    }

    @Test
    fun scaricaDallaReleaseDelPacchetto() {
        fun info(tag: String) = UpdateInfo.parse(
            """{"packages": {"android": {"file": "mugenx.apk", "tag": "$tag", "sha256": "$sha", "versionCode": 5, "versionName": "0.5.0"}}}""",
        )!!
        val latest = "https://github.com/me/app/releases/latest/download"
        assertEquals("https://github.com/me/app/releases/download/v0.5.0/mugenx.apk", info("v0.5.0").packageUrl("$latest/"))
        assertEquals("$latest/mugenx.apk", info("../other").packageUrl(latest))
        assertEquals("$latest/mugenx.apk", UpdateInfo.parse(json)!!.packageUrl(latest))
        assertEquals("https://example.com/mugenx.apk", info("v0.5.0").packageUrl("https://example.com"))
    }

    @Test
    fun versioneDelPacchettoDellaPiattaforma() {
        val split = """{"versionCode": 4, "versionName": "0.4.0", "changelog": "android notes",
            "apk": "mugenx.apk", "sha256": "$sha", "size": 5,
            "packages": {
              "android": {"file": "mugenx.apk", "sha256": "$sha", "size": 5,
                          "versionCode": 4, "versionName": "0.4.0", "changelog": "android notes"},
              "windows-msi": {"file": "mugenx-windows.msi", "sha256": "$shaWin", "size": 20,
                              "versionCode": 3, "versionName": "0.3.0", "changelog": "windows notes"}}}"""
        val win = UpdateInfo.parse(split, "windows-msi")!!
        assertEquals(3, win.versionCode)
        assertEquals("0.3.0", win.versionName)
        assertEquals("windows notes", win.changelog)
        val android = UpdateInfo.parse(split, UpdateInfo.ANDROID)!!
        assertEquals(4, android.versionCode)
        assertEquals("android notes", android.changelog)
    }
}
