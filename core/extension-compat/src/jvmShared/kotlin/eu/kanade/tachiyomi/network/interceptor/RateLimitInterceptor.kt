package eu.kanade.tachiyomi.network.interceptor

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@Deprecated("Use the version with kotlin.time APIs instead.")
fun OkHttpClient.Builder.rateLimit(
    permits: Int,
    period: Long = 1,
    unit: TimeUnit = TimeUnit.SECONDS,
): OkHttpClient.Builder = addInterceptor(RateLimitInterceptor(null, permits, unit.toMillis(period)))

fun OkHttpClient.Builder.rateLimit(
    permits: Int,
    period: Duration = 1.seconds,
): OkHttpClient.Builder = addInterceptor(RateLimitInterceptor(null, permits, period.inWholeMilliseconds))

/**
 * Sliding-window limiter: each request waits until fewer than [permits] requests started in the
 * last [periodMs]. With [host] set, only requests to that host are limited.
 */
internal class RateLimitInterceptor(
    private val host: String?,
    private val permits: Int,
    private val periodMs: Long,
) : Interceptor {
    private val requestTimes = ArrayDeque<Long>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (host != null && request.url.host != host) return chain.proceed(request)
        val call = chain.call()
        while (true) {
            if (call.isCanceled()) throw IOException("Canceled")
            var wait = 0L
            synchronized(requestTimes) {
                val now = System.currentTimeMillis()
                while (requestTimes.isNotEmpty() && requestTimes.first() <= now - periodMs) requestTimes.removeFirst()
                if (requestTimes.size < permits.coerceAtLeast(1)) {
                    requestTimes.addLast(now)
                } else {
                    wait = requestTimes.first() + periodMs - now
                }
            }
            if (wait <= 0) break
            try {
                Thread.sleep(wait.coerceIn(10, 1_000))
            } catch (e: InterruptedException) {
                throw IOException(e)
            }
        }
        return chain.proceed(request)
    }
}
