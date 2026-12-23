package eu.kanade.tachiyomi.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/** Cookies kept in the system WebView store, so they survive restarts and match the WebView's. */
class AndroidCookieJar : CookieJar {
    private val manager: CookieManager? = runCatching { CookieManager.getInstance() }.getOrNull()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val manager = manager ?: return
        val urlString = url.toString()
        cookies.forEach { manager.setCookie(urlString, it.toString()) }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = get(url)

    fun get(url: HttpUrl): List<Cookie> {
        val cookies = manager?.getCookie(url.toString()) ?: return emptyList()
        return cookies.split(";").mapNotNull { Cookie.parse(url, it.trim()) }
    }

    fun remove(url: HttpUrl, cookieNames: List<String>? = null, maxAge: Int = -1): Int {
        val manager = manager ?: return 0
        val urlString = url.toString()
        val cookies = manager.getCookie(urlString) ?: return 0
        fun List<String>.filterNames(): List<String> =
            if (cookieNames != null) filter { it in cookieNames } else this
        return cookies.split(";")
            .map { it.substringBefore("=").trim() }
            .filterNames()
            .onEach { manager.setCookie(urlString, "$it=;Max-Age=$maxAge") }
            .count()
    }

    fun removeAll() {
        manager?.removeAllCookies {}
    }
}
