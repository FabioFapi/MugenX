package com.rix.mugenx.desktop

import com.rix.mugenx.core.common.AppLog
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * Keeps one running app per data folder: closing the window can leave the app in the tray, and
 * starting it again must show that one.
 *
 *  - [claim] takes a lock on <name>.lock, which the system releases when the process ends, even
 *    after a crash. When another process holds it, the message (a link, or [OPEN]) is handed to
 *    that process and claim answers false: this one must exit. It keeps trying for a while, since
 *    the other may still be starting (not listening yet) or closing (the lock is about to be free).
 *  - [listen] receives the messages on a loopback port, written with a random secret in
 *    <name>.port, which only the user can read. A message counts as delivered once acknowledged.
 *  - [stopListening] is called when the app starts closing, so a new start waits and then opens.
 *
 * Where the folder cannot be locked the app starts anyway.
 */
internal class SingleInstance(private val dir: File, private val name: String) {
    private var lockChannel: FileChannel? = null

    @Volatile
    private var server: ServerSocket? = null

    private val portFile get() = File(dir, "$name.port")

    fun claim(message: String, timeoutMs: Long = CLAIM_TIMEOUT_MS): Boolean {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000
        while (true) {
            if (lock()) return true
            if (send(message)) return false
            if (System.nanoTime() >= deadline) {
                AppLog.w(TAG, "the running app does not answer")
                return false
            }
            Thread.sleep(RETRY_MS)
        }
    }

    fun send(message: String): Boolean = runCatching {
        val (port, secret) = portFile.readLines()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port.toInt()), SOCKET_TIMEOUT_MS)
            socket.soTimeout = SOCKET_TIMEOUT_MS
            socket.getOutputStream().write("$secret\n$message\n".toByteArray())
            socket.getInputStream().bufferedReader().readLine() == ACK
        }
    }.getOrDefault(false)

    fun listen(onMessage: (String) -> Unit) {
        runCatching {
            val secret = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            val socket = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
            server = socket
            portFile.apply {
                parentFile.mkdirs()
                delete()
                createNewFile()
                setReadable(false, false)
                setReadable(true, true)
                writeText("${socket.localPort}\n$secret\n")
                deleteOnExit()
            }
            thread(isDaemon = true, name = "mugenx-instance") {
                while (true) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    runCatching { client.use { receive(it, secret, onMessage) } }
                        .onFailure { AppLog.w(TAG, "message not received", it) }
                }
            }
        }.onFailure { AppLog.w(TAG, "listener not started", it) }
    }

    fun stopListening() {
        runCatching { server?.close() }
    }

    private fun receive(client: Socket, secret: String, onMessage: (String) -> Unit) {
        client.soTimeout = SOCKET_TIMEOUT_MS
        val reader = client.getInputStream().bufferedReader()
        if (reader.readLine() != secret) return
        val message = reader.readLine() ?: return
        onMessage(message)
        client.getOutputStream().write("$ACK\n".toByteArray())
    }

    private fun lock(): Boolean {
        val channel = try {
            dir.mkdirs()
            RandomAccessFile(File(dir, "$name.lock"), "rw").channel
        } catch (e: IOException) {
            AppLog.w(TAG, "lock file not available", e)
            return true
        }
        val locked = try {
            channel.tryLock() != null
        } catch (_: OverlappingFileLockException) {
            false
        } catch (e: IOException) {
            AppLog.w(TAG, "locks not supported", e)
            true
        }
        if (locked) lockChannel = channel else channel.close()
        return locked
    }

    companion object {
        const val OPEN = "open"
        private const val ACK = "ok"
        private const val TAG = "SingleInstance"
        private const val CLAIM_TIMEOUT_MS = 15_000L
        private const val RETRY_MS = 200L
        private const val SOCKET_TIMEOUT_MS = 2_000
    }
}
