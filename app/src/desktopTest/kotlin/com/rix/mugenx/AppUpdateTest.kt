package com.rix.mugenx

import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.data.update.AppInstaller
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.data.update.UpdateManager
import com.rix.mugenx.core.data.update.UpdateState
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/** The update check against a server that answers as the files of a GitHub release do. */
class AppUpdateTest {
    private val pkg = ByteArray(300_000) { (it % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(pkg).joinToString("") { "%02x".format(it) }

    private class Installer : AppInstaller {
        val installed = CompletableDeferred<ByteArray>()
        override val supported = true
        override val packageKey = "windows-msi"
        override fun install(packageFile: Path) { installed.complete(packageFile.toFile().readBytes()) }
    }

    private fun withServer(files: () -> Map<String, ByteArray>, test: suspend (check: (Int, String) -> UpdateManager, Installer) -> Unit) = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val name = exchange.requestURI.path.removePrefix("/")
            val body = files()[name.removePrefix("stored/")]
            when {
                body == null -> exchange.sendResponseHeaders(404, -1)
                !name.startsWith("stored/") -> {
                    exchange.responseHeaders.add("Location", "/stored/$name")
                    exchange.sendResponseHeaders(302, -1)
                }
                else -> {
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
            }
            exchange.close()
        }
        server.start()
        val root = Files.createTempDirectory("update").toFile()
        val app = koinApplication {
            modules(
                appModules(UpdateConfig("", 1, "1", false), WatchPartyConfig("")) +
                    module { single { AppPaths(root.toOkioPath(), File(root, "cache").toOkioPath(), File(root, "downloads").toOkioPath()) } },
            )
        }
        try {
            val installer = Installer()
            test({ code, name ->
                val config = UpdateConfig("http://127.0.0.1:${server.address.port}", code, name, isDebugBuild = false)
                UpdateManager(app.koin.get(), app.koin.get(), installer, config, app.koin.get()).also { it.check() }
            }, installer)
        } finally {
            app.close()
            server.stop(0)
            root.deleteRecursively()
        }
    }

    private suspend fun UpdateManager.settled(): UpdateState = withTimeout(10_000) {
        state.first { it != UpdateState.Idle && it != UpdateState.Checking && it !is UpdateState.Downloading }
    }

    private fun release(sha: String) = mapOf(
        "version.json" to """{"packages":{"windows-msi":{"file":"app.msi","sha256":"$sha","size":${pkg.size},"versionCode":3,"versionName":"0.3.0"}}}""".toByteArray(),
        "app.msi" to pkg,
    )

    @Test
    fun findsDownloadsAndInstallsOnlyANewerVersion() = withServer({ release(sha) }) { check, installer ->
        assertEquals(UpdateState.UpToDate, check(3, "0.3.0").settled())
        assertEquals(UpdateState.UpToDate, check(4, "0.4.0").settled())
        assertIs<UpdateState.Available>(check(3, "0.2.0").settled())
        val updates = check(2, "0.2.0")
        updates.downloadAndInstall(assertIs<UpdateState.Available>(updates.settled()).info)
        assertContentEquals(pkg, withTimeout(10_000) { installer.installed.await() })
    }

    @Test
    fun onlyTheCheckAtStartupOffersTheNewVersionAndOnlyOnce() = withServer({ release(sha) }) { check, _ ->
        val updates = check(2, "0.2.0")
        assertIs<UpdateState.Available>(updates.settled())
        assertEquals(false, updates.promptVisible.value)
        updates.checkAtStartup()
        withTimeout(10_000) { updates.promptVisible.first { it } }
        updates.dismissPrompt()
        updates.checkAtStartup()
        assertIs<UpdateState.Available>(updates.settled())
        assertEquals(false, updates.promptVisible.value)
    }

    @Test
    fun aDamagedPackageIsNotInstalled() = withServer({ release("0".repeat(64)) }) { check, installer ->
        val updates = check(2, "0.2.0")
        updates.downloadAndInstall(assertIs<UpdateState.Available>(updates.settled()).info)
        assertIs<UpdateState.Error>(withTimeout(10_000) { updates.state.first { it is UpdateState.Error } })
        assertEquals(false, installer.installed.isCompleted)
    }

    @Test
    fun aPrivateRepositoryIsAnErrorThatCanBeRetried() {
        var files = emptyMap<String, ByteArray>()
        withServer({ files }) { check, _ ->
            val updates = check(2, "0.2.0")
            assertNull(assertIs<UpdateState.Error>(updates.settled()).info)
            files = release(sha)
            updates.check()
            assertIs<UpdateState.Available>(withTimeout(10_000) { updates.state.first { it is UpdateState.Available } })
        }
    }
}
