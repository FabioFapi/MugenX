package com.rix.mugenx.core.sync.tv

import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.rix.mugenx.core.common.ioDispatcher
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.ByteString
import okio.ByteString.Companion.toByteString

/*
 * The channel between phone and TV: one request and one reply per connection, each a frame of
 * length, nonce and AES-256-GCM ciphertext. The direction is authenticated too, so a frame sent
 * back to its sender is refused. Plain sockets: the network only ever sees ciphertext.
 */

private const val NONCE_BYTES = 12
private const val TAG_BITS = 128
private const val MAX_FRAME_BYTES = 16 * 1024
private const val ACCEPT_POLL_MS = 500
private const val READ_TIMEOUT_MS = 5_000
private const val CONNECT_TIMEOUT_MS = 3_000

private const val REPLY_TIMEOUT_MS = 90_000

private const val FROM_PHONE = "mugenx-tv-1:request"
private const val FROM_TV = "mugenx-tv-1:reply"

private val random = SecureRandom()
private val json = Json { ignoreUnknownKeys = true }

private val UNREACHABLE = listOf("docker", "veth", "br-", "virbr", "vmnet", "vboxnet", "tun", "tap", "rmnet", "wg")

internal actual fun homeAddresses(): List<String> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { net -> net.isUp && !net.isLoopback && !net.isPointToPoint && UNREACHABLE.none { net.name.startsWith(it) } }
        .flatMap { net -> net.inetAddresses.toList().filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress } }
        .filter(TvSignInCode::isHomeAddress)
        .distinct()
        .take(3)
}.getOrDefault(emptyList())

internal actual fun newTvKey(): ByteString = ByteArray(TvSignInCode.KEY_BYTES).also(random::nextBytes).toByteString()

internal actual suspend fun receiveTvSignIn(
    key: ByteString,
    onListening: suspend (port: Int) -> Unit,
    handle: suspend (TvSignInRequest) -> TvSignInReply,
) = withContext(ioDispatcher) {
    ServerSocket(0).use { server ->
        server.soTimeout = ACCEPT_POLL_MS
        onListening(server.localPort)
        while (true) {
            currentCoroutineContext().ensureActive()
            val phone = try {
                server.accept()
            } catch (_: SocketTimeoutException) {
                continue
            }
            val done = phone.use {
                try {
                    it.soTimeout = READ_TIMEOUT_MS
                    val request = json.decodeFromString(TvSignInRequest.serializer(), it.readFrame(key, FROM_PHONE))
                    val reply = handle(request)
                    runCatching { it.writeFrame(key, FROM_TV, json.encodeToString(TvSignInReply.serializer(), reply)) }
                    reply.ok
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
            }
            if (done) break
        }
    }
}

actual suspend fun sendTvSignIn(code: TvSignInCode, request: TvSignInRequest): TvSignInReply = withContext(ioDispatcher) {
    connect(code).use { tv ->
        tv.soTimeout = REPLY_TIMEOUT_MS
        tv.writeFrame(code.key, FROM_PHONE, json.encodeToString(TvSignInRequest.serializer(), request))
        try {
            json.decodeFromString(TvSignInReply.serializer(), tv.readFrame(code.key, FROM_TV))
        } catch (e: java.security.GeneralSecurityException) {
            throw IOException("Not the TV of this code", e)
        }
    }
}

private fun connect(code: TvSignInCode): Socket {
    var failure: IOException? = null
    code.hosts.forEach { host ->
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(host, code.port), CONNECT_TIMEOUT_MS)
            return socket
        } catch (e: IOException) {
            socket.close()
            failure = e
        }
    }
    throw failure ?: IOException("No address")
}

private fun cipher(mode: Int, key: ByteString, nonce: ByteArray, direction: String): Cipher =
    Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key.toByteArray(), "AES"), GCMParameterSpec(TAG_BITS, nonce))
        updateAAD(direction.encodeToByteArray())
    }

private fun Socket.writeFrame(key: ByteString, direction: String, text: String) {
    val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
    val sealed = cipher(Cipher.ENCRYPT_MODE, key, nonce, direction).doFinal(text.encodeToByteArray())
    DataOutputStream(getOutputStream().buffered()).run {
        writeInt(nonce.size + sealed.size)
        write(nonce)
        write(sealed)
        flush()
    }
}

private fun Socket.readFrame(key: ByteString, direction: String): String {
    val input = DataInputStream(getInputStream())
    val size = input.readInt()
    if (size !in NONCE_BYTES + TAG_BITS / 8..MAX_FRAME_BYTES) throw IOException("Bad frame")
    val frame = ByteArray(size).also(input::readFully)
    val nonce = frame.copyOf(NONCE_BYTES)
    return cipher(Cipher.DECRYPT_MODE, key, nonce, direction).doFinal(frame, NONCE_BYTES, size - NONCE_BYTES).decodeToString()
}

actual fun qrCode(text: String): List<BooleanArray> {
    val matrix = Encoder.encode(text, ErrorCorrectionLevel.M, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")).matrix
    return List(matrix.height) { y -> BooleanArray(matrix.width) { x -> matrix.get(x, y).toInt() == 1 } }
}
