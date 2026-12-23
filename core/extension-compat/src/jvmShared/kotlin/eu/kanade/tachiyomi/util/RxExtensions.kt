package eu.kanade.tachiyomi.util

import kotlinx.coroutines.suspendCancellableCoroutine
import rx.Observable
import rx.Subscriber
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Waits for the single value of an RxJava 1 observable (the API of extension library 14). */
internal suspend fun <T> Observable<T>.awaitSingle(): T = suspendCancellableCoroutine { continuation ->
    val subscription = single().subscribe(object : Subscriber<T>() {
        override fun onNext(value: T) {
            if (continuation.isActive) continuation.resume(value)
        }

        override fun onError(error: Throwable) {
            if (continuation.isActive) continuation.resumeWithException(error)
        }

        override fun onCompleted() {}
    })
    continuation.invokeOnCancellation { subscription.unsubscribe() }
}
