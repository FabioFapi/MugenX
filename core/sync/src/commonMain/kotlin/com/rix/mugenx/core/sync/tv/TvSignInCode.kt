package com.rix.mugenx.core.sync.tv

import com.rix.mugenx.core.sync.SupabaseException
import kotlinx.serialization.Serializable
import okio.ByteString
import okio.ByteString.Companion.decodeBase64

/**
 * What the QR code on the TV says: where the TV listens on the home network and the key, made for
 * that code only, that encrypts what the phone sends. The key never crosses the network.
 */
data class TvSignInCode(val hosts: List<String>, val port: Int, val key: ByteString) {
    val uri: String get() = "$PREFIX?h=${hosts.joinToString(",")}&p=$port&k=${key.base64Url().trimEnd('=')}"

    val checkDigits: String
        get() {
            val hash = key.sha256()
            val number = (0 until 4).fold(0L) { sum, i -> sum * 256 + (hash[i].toLong() and 0xff) } % 1_000_000
            return number.toString().padStart(6, '0').chunked(3).joinToString(" ")
        }

    override fun toString(): String = "TvSignInCode($hosts:$port)"

    companion object {
        const val KEY_BYTES = 32
        private const val PREFIX = "mugenx://tv"
        private const val MAX_HOSTS = 4

        fun isCode(uri: String?): Boolean = uri != null && uri.startsWith(PREFIX, ignoreCase = true)

        fun parse(uri: String?): TvSignInCode? {
            if (uri == null || !isCode(uri)) return null
            val query = uri.substringAfter('?', "").split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val hosts = query["h"].orEmpty().split(',')
            val port = query["p"]?.toIntOrNull()?.takeIf { it in 1024..65535 } ?: return null
            val key = query["k"]?.decodeBase64()?.takeIf { it.size == KEY_BYTES } ?: return null
            if (hosts.size > MAX_HOSTS || !hosts.all(::isHomeAddress)) return null
            return TvSignInCode(hosts, port, key)
        }

        fun isHomeAddress(host: String): Boolean {
            val parts = host.split('.').map { part -> part.toIntOrNull()?.takeIf { it in 0..255 && it.toString() == part } ?: return false }
            if (parts.size != 4) return false
            return parts[0] == 10 || (parts[0] == 172 && parts[1] in 16..31) || (parts[0] == 192 && parts[1] == 168)
        }
    }
}

@Serializable
class TvSignInRequest(val url: String, val anonKey: String, val email: String, val password: String)

@Serializable
data class TvSignInReply(val ok: Boolean, val error: SupabaseException.Kind? = null, val message: String? = null)
