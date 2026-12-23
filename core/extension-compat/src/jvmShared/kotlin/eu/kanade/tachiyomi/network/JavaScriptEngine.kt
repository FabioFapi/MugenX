package eu.kanade.tachiyomi.network

import android.content.Context

/**
 * JavaScript evaluation for extensions. This app ships no JavaScript engine: the few extensions
 * that need one fail on the call, which shows as an error of that source only.
 */
@Suppress("UNUSED_PARAMETER", "UNUSED")
class JavaScriptEngine(context: Context) {
    suspend fun <T> evaluate(script: String): T =
        throw UnsupportedOperationException("JavaScript evaluation is not available")
}
