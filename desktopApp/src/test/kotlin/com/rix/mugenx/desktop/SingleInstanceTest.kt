package com.rix.mugenx.desktop

import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Two instances on the same folder stand for two starts of the app. */
class SingleInstanceTest {
    private val dir: File = createTempDirectory("single-instance").toFile()
    private val received = LinkedBlockingQueue<String>()
    private val running = SingleInstance(dir, "app")
    private val second = SingleInstance(dir, "app")

    @AfterTest
    fun cleanUp() {
        running.stopListening()
        dir.deleteRecursively()
    }

    @Test
    fun theSecondStartHandsOverItsMessage() {
        assertTrue(running.claim(SingleInstance.OPEN))
        running.listen(received::add)
        assertFalse(second.claim("mugenx://repo?url=x"))
        assertEquals("mugenx://repo?url=x", received.poll(1, TimeUnit.SECONDS))
    }

    @Test
    fun itWaitsForAnAppThatIsStillStarting() {
        assertTrue(running.claim(SingleInstance.OPEN))
        thread {
            Thread.sleep(500)
            running.listen(received::add)
        }
        assertFalse(second.claim(SingleInstance.OPEN))
        assertEquals(SingleInstance.OPEN, received.poll(1, TimeUnit.SECONDS))
    }

    @Test
    fun aClosingAppTakesNoMessages() {
        assertTrue(running.claim(SingleInstance.OPEN))
        running.listen(received::add)
        running.stopListening()
        assertFalse(second.claim(SingleInstance.OPEN, timeoutMs = 300))
        assertNull(received.poll())
    }

    @Test
    fun aWrongSecretIsIgnored() {
        assertTrue(running.claim(SingleInstance.OPEN))
        running.listen(received::add)
        val port = File(dir, "app.port")
        port.writeText(port.readLines().first() + "\nwrong\n")
        assertFalse(second.send(SingleInstance.OPEN))
        assertNull(received.poll())
    }

    @Test
    fun otherNamesAreIndependent() {
        assertTrue(running.claim(SingleInstance.OPEN))
        assertTrue(SingleInstance(dir, "app-dev").claim(SingleInstance.OPEN))
    }
}
