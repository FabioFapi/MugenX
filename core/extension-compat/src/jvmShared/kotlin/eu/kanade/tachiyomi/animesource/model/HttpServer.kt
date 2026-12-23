package eu.kanade.tachiyomi.animesource.model

import fi.iki.elonen.NanoHTTPD

/**
 * Local server some extensions serve a stream they rebuild on the device with. Videos that need it
 * point to [PLACEHOLDER_URL], which the app replaces with [url] after starting the server. Only
 * this device can reach it.
 */
open class HttpServer : NanoHTTPD(LOOPBACK, 0) {
    val url: String
        get() = "http://$LOOPBACK:$listeningPort"

    companion object {
        const val PLACEHOLDER_URL = "http://localhost:1"
        private const val LOOPBACK = "127.0.0.1"
    }
}
