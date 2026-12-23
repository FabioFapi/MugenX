package eu.kanade.tachiyomi.util

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.okio.decodeFromBufferedSource
import kotlinx.serialization.serializer
import okhttp3.Response
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/*
 * JSON helpers of the extension library. They are inline, so extensions carry their own copy;
 * the class exists for extensions that still reference it.
 */

@Deprecated("Source developers should define their own extension functions for more flexibility")
inline fun <reified T> Response.parseAs(transform: (String) -> String): T {
    val responseBody = transform(body.string())
    return Injekt.get<Json>().decodeFromString(responseBody)
}

@Deprecated("Source developers should define their own extension functions for more flexibility")
@ExperimentalSerializationApi
inline fun <reified T> Response.parseAs(): T = body.source().use {
    Injekt.get<Json>().decodeFromBufferedSource(serializer(), it)
}

@Deprecated("Source developers should define their own extension functions for more flexibility")
inline fun <reified T> String.parseAs(transform: (String) -> String): T =
    Injekt.get<Json>().decodeFromString(transform(this))

@Deprecated("Source developers should define their own extension functions for more flexibility")
inline fun <reified T> String.parseAs(): T = Injekt.get<Json>().decodeFromString(this)
