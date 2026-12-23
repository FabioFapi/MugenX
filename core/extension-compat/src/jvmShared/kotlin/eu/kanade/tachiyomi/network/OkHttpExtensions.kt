package eu.kanade.tachiyomi.network

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.okio.decodeFromBufferedSource
import kotlinx.serialization.serializer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import rx.Observable
import rx.Producer
import rx.Subscription
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

val jsonMime = "application/json; charset=utf-8".toMediaType()

/** Runs the call when subscribed (RxJava 1, used by extension library 14). */
@Deprecated("Use suspend APIs instead")
fun Call.asObservable(): Observable<Response> = Observable.unsafeCreate { subscriber ->
    val call = clone()
    val arbiter = object : AtomicBoolean(), Producer, Subscription {
        override fun request(n: Long) {
            if (n == 0L || !compareAndSet(false, true)) return
            try {
                val response = call.execute()
                if (!subscriber.isUnsubscribed) {
                    subscriber.onNext(response)
                    subscriber.onCompleted()
                }
            } catch (e: Exception) {
                if (!subscriber.isUnsubscribed) subscriber.onError(e)
            }
        }

        override fun unsubscribe() = call.cancel()

        override fun isUnsubscribed(): Boolean = call.isCanceled()
    }
    subscriber.add(arbiter)
    subscriber.setProducer(arbiter)
}

@Deprecated("Use suspend APIs instead")
fun Call.asObservableSuccess(): Observable<Response> = asObservable().doOnNext { response ->
    if (!response.isSuccessful) {
        response.close()
        throw HttpException(response.code)
    }
}

suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!continuation.isCancelled) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, value, _ -> value.close() }
        }
    })
}

suspend fun Call.awaitSuccess(): Response {
    val response = await()
    if (!response.isSuccessful) {
        response.close()
        throw HttpException(response.code)
    }
    return response
}

fun OkHttpClient.newCachelessCallWithProgress(request: Request, listener: ProgressListener): Call =
    newBuilder()
        .cache(null)
        .callTimeout(30, TimeUnit.HOURS)
        .addNetworkInterceptor { chain ->
            val original = chain.proceed(chain.request())
            original.newBuilder().body(ProgressResponseBody(original.body, listener)).build()
        }
        .build()
        .newCall(request)

context(json: Json)
inline fun <reified T> Response.parseAs(): T = decodeFromJsonResponse(serializer(), this)

@OptIn(ExperimentalSerializationApi::class)
context(json: Json)
fun <T> decodeFromJsonResponse(deserializer: DeserializationStrategy<T>, response: Response): T =
    response.body.source().use { json.decodeFromBufferedSource(deserializer, it) }
