package com.rix.mugenx.core.sync.tv

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class TvSignInChannelTest {
    private val key = newTvKey()
    private val request = TvSignInRequest("https://x.supabase.co", "anon", "home@example.com", "s3cret-password")

    @Test
    fun aCodeSurvivesTheTrip() {
        val code = TvSignInCode(listOf("192.168.1.20", "10.0.0.7"), 43210, key)
        assertEquals(code, TvSignInCode.parse(code.uri))
        assertEquals(code.checkDigits, TvSignInCode.parse(code.uri)!!.checkDigits)
        assertFalse(key.base64Url().trimEnd('=') in code.toString())
    }

    @Test
    fun onlyHomeAddressesAreAccepted() {
        fun parse(hosts: String, port: String = "43210", k: String = key.base64Url()) = TvSignInCode.parse("mugenx://tv?h=$hosts&p=$port&k=$k")
        listOf("8.8.8.8", "evil.example.com", "192.168.1.20,8.8.8.8", "172.32.0.1", "127.0.0.1", "192.168.1.020", "", "192.168.1").forEach { assertNull(parse(it), it) }
        assertNull(parse("192.168.1.20", port = "80"))
        assertNull(parse("192.168.1.20", k = "abcd"))
        assertNull(TvSignInCode.parse("mugenx://repo?url=x"))
        assertTrue(parse("172.16.0.1") != null)
    }

    private fun withTv(phone: suspend (TvSignInCode) -> Unit): List<String> = runBlocking {
        val passwords = mutableListOf<String>()
        val port = CompletableDeferred<Int>()
        val tv = launch(Dispatchers.Default) {
            receiveTvSignIn(key, { port.complete(it) }) { passwords += it.password; TvSignInReply(true) }
        }
        withTimeout(20_000) { phone(TvSignInCode(listOf("127.0.0.1"), port.await(), key)) }
        tv.cancel()
        withTimeout(5_000) { tv.join() }
        passwords
    }

    @Test
    fun strangersGetNoAnswerAndDoNotStopIt() {
        val accepted = withTv { code ->
            assertFailsWith<IOException> { sendTvSignIn(code.copy(key = newTvKey()), request) }
            Socket("127.0.0.1", code.port).use { it.getOutputStream().write("GET / HTTP/1.1\r\n\r\n".encodeToByteArray()) }
            Socket("127.0.0.1", code.port).close()
            assertEquals(TvSignInReply(true), sendTvSignIn(code, request))
        }
        assertEquals(listOf(request.password), accepted)
    }

    @Test
    fun theNetworkSeesOnlyCiphertext() {
        val seen = ByteArrayOutputStream()
        withTv { code ->
            ServerSocket(0).use { tap ->
                val relay = thread {
                    tap.accept().use { phone ->
                        Socket("127.0.0.1", code.port).use { tv ->
                            val up = thread { runCatching { phone.getInputStream().tee(tv, seen) } }
                            runCatching { tv.getInputStream().tee(phone, seen) }
                            phone.close()
                            up.join()
                        }
                    }
                }
                assertEquals(TvSignInReply(true), sendTvSignIn(code.copy(port = tap.localPort), request))
                relay.join(5_000)
            }
        }
        val wire = seen.toByteArray().toString(Charsets.ISO_8859_1)
        assertTrue(wire.length > 100)
        listOf(request.password, request.email, request.anonKey, "supabase").forEach { assertFalse(it in wire, it) }
    }

    @Test
    fun anEchoIsNotAReply() = runBlocking {
        ServerSocket(0).use { fake ->
            thread { runCatching { fake.accept().use { it.getInputStream().tee(it, ByteArrayOutputStream()) } } }
            assertFailsWith<IOException> { sendTvSignIn(TvSignInCode(listOf("127.0.0.1"), fake.localPort, key), request) }
        }
        Unit
    }

    private fun java.io.InputStream.tee(to: Socket, copy: ByteArrayOutputStream) {
        val buffer = ByteArray(4096)
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            synchronized(copy) { copy.write(buffer, 0, n) }
            to.getOutputStream().write(buffer, 0, n)
        }
    }
}
