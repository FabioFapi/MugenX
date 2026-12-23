package eu.kanade.tachiyomi.network

import android.content.Context
import android.webkit.WebSettings
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * HTTP client of the extensions, obtained through Injekt. It is the app's client with cookies
 * shared with the system WebView, longer timeouts and a browser user agent added when a request
 * has none.
 */
class NetworkHelper(context: Context) {
    val cookieJar = AndroidCookieJar()

    private val userAgent: String by lazy {
        runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()?.takeIf { it.isNotBlank() } ?: FALLBACK_USER_AGENT
    }

    val client: OkHttpClient = (baseClient ?: OkHttpClient()).newBuilder()
        .cookieJar(cookieJar)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(2, TimeUnit.MINUTES)
        .addInterceptor { chain ->
            val request = chain.request()
            if (request.header("User-Agent") != null) {
                chain.proceed(request)
            } else {
                chain.proceed(request.newBuilder().header("User-Agent", userAgent).build())
            }
        }
        .build()

    @Deprecated("The regular client handles everything", ReplaceWith("client"))
    val cloudflareClient: OkHttpClient
        get() = client

    fun defaultUserAgentProvider(): String = userAgent

    companion object {
        @Volatile
        var baseClient: OkHttpClient? = null

        private const val FALLBACK_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
