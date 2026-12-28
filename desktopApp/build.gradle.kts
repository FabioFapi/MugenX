import java.net.URI
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

/*
 * Desktop application (Linux, Windows, macOS) on the shared multiplatform modules.
 *   ./gradlew :desktopApp:run                         run from sources
 *   ./gradlew :desktopApp:packageDistributionForCurrentOS   installer for the current OS
 *     (.deb/.rpm on Linux, .msi on Windows, .dmg on macOS; each must be built on its own OS)
 *   ./gradlew :desktopApp:packageWindowsPortableZip -PdesktopJavaHome=/path/to/jdk
 *                                                    portable Windows .zip (from any OS; ProGuard
 *                                                    needs a full JDK with jmods)
 * Video playback uses libmpv, with libVLC via vlcj as the fallback.
 * Windows and macOS builds ship both (prepareBundledMpv/prepareBundledMpvMac and
 * prepareBundledVlc/prepareBundledVlcMac), so users do not have to install anything; on Linux the
 * installed libmpv (libmpv2) or VLC is used.
 * The Linux release folder gets the JetBrains Runtime (linkLinuxRuntime) in place of the JDK's own
 * runtime: it is the one that also has a Wayland toolkit (see LinuxToolkit).
 */

val appVersion: String = providers.gradleProperty("mugenx.versionName").get()
val appVersionCode: Int = providers.gradleProperty("mugenx.versionCode").get().toInt()

val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

fun localProp(name: String): String? = localProps.getProperty("mugenx.$name") ?: localProps.getProperty("composestream.$name")

val supabaseUrl: String = (System.getenv("SUPABASE_URL") ?: localProp("supabaseUrl").orEmpty()).trim().trimEnd('/')
val supabaseKey: String = (System.getenv("SUPABASE_KEY") ?: localProp("supabaseKey").orEmpty()).trim()

val roomsUrl: String = (
    System.getenv("ROOMS_URL")
        ?: localProp("roomsUrl")
        ?: localProps.getProperty("ROOMS_URL").orEmpty()
    ).trimEnd('/')

val tmdbApiKey: String = (System.getenv("TMDB_API_KEY") ?: localProps.getProperty("tmdb.apiKey").orEmpty()).trim()

val malClientId: String = (System.getenv("MAL_CLIENT_ID") ?: localProps.getProperty("mal.clientId").orEmpty()).trim()

val simklClientId: String = (System.getenv("SIMKL_CLIENT_ID") ?: localProps.getProperty("simkl.clientId").orEmpty()).trim()
val googleClientId: String = (System.getenv("GOOGLE_CLIENT_ID") ?: localProps.getProperty("google.clientId").orEmpty()).trim()
val googleClientSecret: String = (System.getenv("GOOGLE_CLIENT_SECRET") ?: localProps.getProperty("google.clientSecret").orEmpty()).trim()

val updateUrl: String = providers.gradleProperty("mugenx.updateUrl").get()

dependencies {
    implementation(project(":app"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.jna)
    implementation(libs.dbus.java.core)
    implementation(libs.jbr.api)
    implementation(project.dependencies.platform(libs.koin.bom))
    implementation(libs.koin.core)
    testImplementation(kotlin("test"))
}

val generateDesktopBuildConfig by tasks.registering {
    val outputDir = layout.buildDirectory.dir("generated/buildConfig/kotlin")
    val version = appVersion
    val versionCode = appVersionCode
    val update = updateUrl
    val rooms = roomsUrl
    val sbUrl = supabaseUrl
    val sbKey = supabaseKey
    val tmdbKey = tmdbApiKey
    val malId = malClientId
    val simklId = simklClientId
    val googleId = googleClientId
    val googleSecret = googleClientSecret
    inputs.property("version", version)
    inputs.property("versionCode", versionCode)
    inputs.property("updateUrl", update)
    inputs.property("roomsUrl", rooms)
    inputs.property("supabaseUrl", sbUrl)
    inputs.property("supabaseKey", sbKey)
    inputs.property("tmdbApiKey", tmdbKey)
    inputs.property("malClientId", malId)
    inputs.property("simklClientId", simklId)
    inputs.property("googleClientId", googleId)
    inputs.property("googleClientSecret", googleSecret)
    outputs.dir(outputDir)
    doLast {
        val file = outputDir.get().file("com/rix/mugenx/desktop/DesktopBuildConfig.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            "package com.rix.mugenx.desktop\n\ninternal object DesktopBuildConfig {\n" +
                "    const val VERSION_NAME = \"$version\"\n" +
                "    const val VERSION_CODE = $versionCode\n" +
                "    const val UPDATE_URL = \"$update\"\n" +
                "    const val ROOMS_URL = \"$rooms\"\n" +
                "    const val SUPABASE_URL = \"$sbUrl\"\n" +
                "    const val SUPABASE_KEY = \"$sbKey\"\n" +
                "    const val TMDB_API_KEY = \"$tmdbKey\"\n" +
                "    const val MAL_CLIENT_ID = \"$malId\"\n" +
                "    const val SIMKL_CLIENT_ID = \"$simklId\"\n" +
                "    const val GOOGLE_CLIENT_ID = \"$googleId\"\n" +
                "    const val GOOGLE_CLIENT_SECRET = \"$googleSecret\"\n}\n",
        )
    }
}

val vlcVersion = "3.0.24"
val vlcWindowsSha256 = "fcf30850371ad10c9373cc4f0f4501e7dee49e3e9ae9f20c72fb2661a1ca6323"
val vlcUnusedPluginDirs = listOf(
    "gui", "lua", "visualization", "control", "services_discovery",
    "access_output", "mux", "stream_out", "video_splitter",
)

val windowsJreUrl = "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jre_x64_windows_hotspot_21.0.13.1_2.zip"
val windowsJreSha256 = "e15ee1e54a5a3b38027a09cedfa87bc3348d7dd3ce50866dd3d9671d7fffc6c1"

abstract class DownloadVerified : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:OutputFile abstract val output: RegularFileProperty

    @TaskAction
    fun download() {
        val file = output.get().asFile
        fun digest(): String = MessageDigest.getInstance("SHA-256").let { md ->
            file.inputStream().use { input ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    md.update(buffer, 0, read)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }
        if (file.isFile && digest() == sha256.get()) return
        file.parentFile.mkdirs()
        logger.lifecycle("Downloading ${url.get()}")
        URI(url.get()).toURL().openStream().use { input -> file.outputStream().use { input.copyTo(it) } }
        val actual = digest()
        if (actual != sha256.get()) {
            file.delete()
            throw GradleException("Checksum mismatch for ${url.get()}: expected ${sha256.get()}, got $actual")
        }
    }
}

val downloadVlcWindows by tasks.registering(DownloadVerified::class) {
    url.set("https://download.videolan.org/pub/videolan/vlc/$vlcVersion/win64/vlc-$vlcVersion-win64.zip")
    sha256.set(vlcWindowsSha256)
    output.set(layout.buildDirectory.file("downloads/vlc-$vlcVersion-win64.zip"))
}

val downloadWindowsJre by tasks.registering(DownloadVerified::class) {
    url.set(windowsJreUrl)
    sha256.set(windowsJreSha256)
    output.set(layout.buildDirectory.file("downloads/" + windowsJreUrl.substringAfterLast('/')))
}

val bundledLibsRoot = layout.buildDirectory.dir("bundledLibs")
val prepareBundledVlc by tasks.registering(Sync::class) {
    val prefix = "vlc-$vlcVersion/"
    from(downloadVlcWindows.flatMap { it.output }.map { zipTree(it) }) {
        include("${prefix}libvlc.dll", "${prefix}libvlccore.dll", "${prefix}COPYING.txt", "${prefix}plugins/**")
        exclude("${prefix}plugins/plugins.dat")
        vlcUnusedPluginDirs.forEach { exclude("${prefix}plugins/$it/**") }
        eachFile { path = path.removePrefix(prefix) }
        includeEmptyDirs = false
    }
    into(bundledLibsRoot.map { it.dir("windows-x64/vlc") })
}

val isWindowsHost = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
if (isWindowsHost) {
    tasks.matching { it.name.startsWith("prepareAppResources") }.configureEach { dependsOn(prepareBundledVlc) }
}

val macVlcApp: String = providers.gradleProperty("macVlcApp").getOrElse("/Applications/VLC.app")
val prepareBundledVlcMac by tasks.registering(Sync::class) {
    val app = File(macVlcApp)
    val libvlc = app.resolve("Contents/MacOS/lib/libvlc.dylib")
    from(app.resolve("Contents/MacOS/lib")) { into("lib") }
    from(app.resolve("Contents/MacOS/plugins")) {
        exclude("plugins.dat")
        into("plugins")
    }
    from(app.resolve("Contents/Resources")) { include("COPYING*") }
    into(bundledLibsRoot.map { it.dir("macos/vlc") })
    doFirst {
        if (!libvlc.isFile) {
            throw GradleException("libVLC not found in $app: install VLC (brew install --cask vlc) or pass -PmacVlcApp=/path/to/VLC.app")
        }
    }
}

val isMacHost = System.getProperty("os.name").startsWith("Mac", ignoreCase = true)
if (isMacHost) {
    tasks.matching { it.name.startsWith("prepareAppResources") }.configureEach { dependsOn(prepareBundledVlcMac) }
}

val mpvWindowsArchive = "mpv-dev-x86_64-20261101-git-48fca90e8c.7z"
val mpvWindowsSha256 = "30d3f9fa121ce24638610a9ae52f8957743f9dea416dd37dc4ff7e43589ef843"
val sevenZip: String = providers.gradleProperty("sevenZip").getOrElse("7z")

val downloadMpvWindows by tasks.registering(DownloadVerified::class) {
    url.set("https://downloads.sourceforge.net/project/mpv-player-windows/libmpv/$mpvWindowsArchive")
    sha256.set(mpvWindowsSha256)
    output.set(layout.buildDirectory.file("downloads/$mpvWindowsArchive"))
}

val extractMpvWindows by tasks.registering(Exec::class) {
    val archive = downloadMpvWindows.flatMap { it.output }
    val outputDir = layout.buildDirectory.dir("mpvWindows")
    inputs.file(archive)
    outputs.dir(outputDir)
    doFirst { outputDir.get().asFile.apply { deleteRecursively(); mkdirs() } }
    commandLine(sevenZip, "e", "-y", archive.get().asFile.absolutePath, "libmpv-2.dll", "-o${outputDir.get().asFile.absolutePath}")
}

val prepareBundledMpv by tasks.registering(Sync::class) {
    from(extractMpvWindows) { include("libmpv-2.dll") }
    into(bundledLibsRoot.map { it.dir("windows-x64/mpv") })
}

if (isWindowsHost) {
    tasks.matching { it.name.startsWith("prepareAppResources") }.configureEach { dependsOn(prepareBundledMpv) }
}

val macMpvLib: String? = providers.gradleProperty("macMpvLib").orNull
val prepareBundledMpvMac by tasks.registering(Exec::class) {
    val outputDir = bundledLibsRoot.map { it.dir("macos/mpv") }
    outputs.dir(outputDir)
    val source = macMpvLib
    doFirst { outputDir.get().asFile.apply { deleteRecursively(); mkdirs() } }
    commandLine(
        "bash", "-euo", "pipefail", "-c",
        """
        out="${'$'}1"
        lib="${'$'}{2:-}"
        if [ -z "${'$'}lib" ]; then lib="${'$'}(brew --prefix mpv)/lib/libmpv.2.dylib"; fi
        [ -f "${'$'}lib" ] || { echo "libmpv not found (${'$'}lib): brew install mpv dylibbundler, or -PmacMpvLib=..."; exit 1; }
        command -v dylibbundler >/dev/null || { echo "dylibbundler missing: brew install dylibbundler"; exit 1; }
        cp "${'$'}lib" "${'$'}out/libmpv.2.dylib"
        chmod u+w "${'$'}out/libmpv.2.dylib"
        install_name_tool -id @loader_path/libmpv.2.dylib "${'$'}out/libmpv.2.dylib"
        dylibbundler -of -b -x "${'$'}out/libmpv.2.dylib" -d "${'$'}out" -p @loader_path/
        # dylibbundler turns every rpath of a library into @loader_path/, and macOS does not load a
        # library that has the same one twice (libmpv has two: the Swift ones).
        for f in "${'$'}out"/*.dylib; do
          otool -l "${'$'}f" | awk '${'$'}1 == "cmd" { rpath = ${'$'}2 == "LC_RPATH" } rpath && ${'$'}1 == "path" { print ${'$'}2 }' |
            sort | uniq -c | while read -r count path; do
              for ((i = 1; i < count; i++)); do install_name_tool -delete_rpath "${'$'}path" "${'$'}f"; done
            done
          codesign --force --sign - "${'$'}f"
        done
        """.trimIndent(),
        "prepareBundledMpvMac",
        outputDir.get().asFile.absolutePath,
        source.orEmpty(),
    )
}

if (isMacHost) {
    tasks.matching { it.name.startsWith("prepareAppResources") }.configureEach { dependsOn(prepareBundledMpvMac) }
}

val windowsJdkUrl = "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jdk_x64_windows_hotspot_21.0.13.1_2.zip"
val windowsJdkSha256 = "bbebea1469996b276683c9299c227b294f85c847039c82633218186a4ad4fbf2"

val downloadWindowsJdk by tasks.registering(DownloadVerified::class) {
    url.set(windowsJdkUrl)
    sha256.set(windowsJdkSha256)
    output.set(layout.buildDirectory.file("downloads/" + windowsJdkUrl.substringAfterLast('/')))
}

abstract class ExtractWindowsLauncher : DefaultTask() {
    @get:InputFile abstract val jdkZip: RegularFileProperty
    @get:OutputFile abstract val output: RegularFileProperty

    @TaskAction
    fun extract() {
        val launcher = "classes/jdk/jpackage/internal/resources/jpackageapplauncherw.exe"
        ZipFile(jdkZip.get().asFile).use { jdk ->
            val jmod = jdk.entries().asSequence().firstOrNull { it.name.endsWith("/jmods/jdk.jpackage.jmod") }
                ?: throw GradleException("jdk.jpackage.jmod not found in ${jdkZip.get().asFile.name}")
            jdk.getInputStream(jmod).use { raw ->
                raw.skipNBytes(4)
                val zip = ZipInputStream(raw)
                while (true) {
                    val entry = zip.nextEntry ?: throw GradleException("$launcher not found in jdk.jpackage.jmod")
                    if (entry.name == launcher) {
                        output.get().asFile.apply { parentFile.mkdirs() }.outputStream().use { zip.copyTo(it) }
                        return
                    }
                }
            }
        }
    }
}

val extractWindowsLauncher by tasks.registering(ExtractWindowsLauncher::class) {
    jdkZip.set(downloadWindowsJdk.flatMap { it.output })
    output.set(layout.buildDirectory.file("windowsLauncher/MugenX.exe"))
}

val windowsSkiko: Configuration by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
dependencies {
    windowsSkiko(
        provider {
            val skiko = configurations.runtimeClasspath.get().incoming.resolutionResult.allComponents
                .mapNotNull { it.moduleVersion }
                .first { it.group == "org.jetbrains.skiko" && it.name == "skiko-awt" }
            "org.jetbrains.skiko:skiko-awt-runtime-windows-x64:${skiko.version}"
        },
    )
}

val windowsJavaOptions = listOf(
    "-Djpackage.app-version=$appVersion",
    "-Dcompose.application.resources.dir=\$APPDIR\\resources",
    "-Dcompose.application.configure.swing.globals=true",
    "-Dskiko.library.path=\$APPDIR",
)

val linuxJbrVersion = "25.0.5.1-linux-x64-b635.117"
val linuxJbrSha256 = "adce2db77f2068beec2554e3d6b5ed686030fbc1c1292a84cb75e68b9a63763b"

val downloadLinuxJbr by tasks.registering(DownloadVerified::class) {
    url.set("https://cache-redirector.jetbrains.com/intellij-jbr/jbrsdk-$linuxJbrVersion.tar.gz")
    sha256.set(linuxJbrSha256)
    output.set(layout.buildDirectory.file("downloads/jbrsdk-$linuxJbrVersion.tar.gz"))
}

abstract class LinkLinuxRuntime : DefaultTask() {
    @get:InputFile abstract val jdk: RegularFileProperty
    @get:Input abstract val modules: ListProperty<String>
    @get:OutputDirectory abstract val output: DirectoryProperty
    @get:Inject abstract val exec: ExecOperations

    @TaskAction
    fun link() {
        val home = temporaryDir.resolve("jdk").apply { deleteRecursively(); mkdirs() }
        exec.exec { commandLine("tar", "-xzf", jdk.get().asFile.path, "-C", home.path, "--strip-components=1") }
        val runtime = output.get().asFile.apply { deleteRecursively() }
        exec.exec {
            commandLine(
                "$home/bin/jlink", "--add-modules", modules.get().joinToString(","),
                "--strip-debug", "--no-man-pages", "--no-header-files", "--output", runtime.path,
            )
        }
        home.deleteRecursively()
    }
}

val packagedModules = listOf("java.sql", "jdk.unsupported", "java.naming", "jdk.httpserver", "jdk.security.auth", "java.xml")

val linkLinuxRuntime by tasks.registering(LinkLinuxRuntime::class) {
    jdk.set(downloadLinuxJbr.flatMap { it.output })
    modules.set(listOf("java.base", "java.desktop", "java.logging", "jdk.crypto.ec") + packagedModules)
    output.set(layout.buildDirectory.dir("linuxRuntime"))
}

if (System.getProperty("os.name") == "Linux" && System.getProperty("os.arch") == "amd64") {
    tasks.matching { it.name == "createReleaseDistributable" }.configureEach {
        val runtime = linkLinuxRuntime.flatMap { it.output }
        val packaged = layout.buildDirectory.dir("compose/binaries/main-release/app/MugenX/lib/runtime")
        inputs.dir(runtime).withPropertyName("linuxRuntime")
        doLast {
            val target = packaged.get().asFile
            check(target.isDirectory) { "Java runtime not found in $target" }
            target.deleteRecursively()
            check(ProcessBuilder("cp", "-a", runtime.get().asFile.path, target.path).inheritIO().start().waitFor() == 0) {
                "Java runtime not copied to $target"
            }
        }
    }
}

val windowsPortableDir = layout.buildDirectory.dir("windowsPortable/MugenX")
val prepareWindowsPortable by tasks.registering(Sync::class) {
    into(windowsPortableDir)
    from(tasks.named("proguardReleaseJars")) {
        include("*.jar")
        into("app")
    }
    from(windowsSkiko) { into("app") }
    from(windowsSkiko.elements.map { jars -> jars.map { zipTree(it) } }) {
        include("*.dll", "*.dll.sha256", "icudtl.dat")
        into("app")
    }
    from(prepareBundledVlc) { into("app/resources/vlc") }
    from(prepareBundledMpv) { into("app/resources/mpv") }
    from(downloadWindowsJre.flatMap { it.output }.map { zipTree(it) }) {
        eachFile { path = "runtime/" + path.substringAfter('/') }
        includeEmptyDirs = false
    }
    from(extractWindowsLauncher)
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    filePermissions { user { read = true; write = true } }

    val options = windowsJavaOptions
    val outputDir = windowsPortableDir
    doLast {
        val appDir = outputDir.get().dir("app").asFile
        val jars = appDir.listFiles { f -> f.name.endsWith(".jar") }!!.map { it.name }.sorted()
        appDir.resolve("MugenX.cfg").writeText(
            buildString {
                append("[Application]\r\n")
                jars.forEach { append("app.classpath=\$APPDIR\\").append(it).append("\r\n") }
                append("app.mainclass=com.rix.mugenx.desktop.MainKt\r\n\r\n")
                append("[JavaOptions]\r\n")
                options.forEach { append("java-options=").append(it).append("\r\n") }
            },
        )
    }
}

val packageWindowsPortableZip by tasks.registering(Zip::class) {
    group = "compose desktop"
    description = "Portable MugenX for Windows (release build, libmpv and VLC included, nothing to install)"
    from(prepareWindowsPortable) { into("MugenX") }
    archiveFileName.set("MugenX-$appVersion-windows-x64-portable.zip")
    destinationDirectory.set(layout.buildDirectory.dir("compose/binaries/portable"))
    isZip64 = true
}

kotlin {
    sourceSets.getByName("main").kotlin.srcDir(generateDesktopBuildConfig)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

compose.desktop {
    application {
        mainClass = "com.rix.mugenx.desktop.MainKt"
        providers.gradleProperty("desktopJavaHome").orNull?.let { javaHome = it }
        if (System.getProperty("os.name") == "Linux") {
            jvmArgs("--add-opens=java.desktop/java.awt=ALL-UNNAMED", "--add-opens=java.desktop/sun.awt.wl=ALL-UNNAMED")
        }

        buildTypes.release.proguard {
            configurationFiles.from(project.file("proguard-rules.pro"))
            obfuscate.set(false)
            optimize.set(false)
        }

        nativeDistributions {
            appResourcesRootDir.set(bundledLibsRoot)
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.AppImage)
            packageName = "MugenX"
            packageVersion = appVersion
            description = "Content aggregator with an extensible provider/plugin system"
            vendor = "MugenX"
            modules(*packagedModules.toTypedArray())

            linux {
                packageName = "mugenx"
                debMaintainer = "mugenx@users.noreply.github.com"
                menuGroup = "AudioVideo"
                iconFile.set(project.file("icons/icon.png"))
            }
            windows {
                menuGroup = "MugenX"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "7d0c6f4e-2a4b-4d55-9b7a-1c3f5e2b9a10"
                iconFile.set(project.file("icons/icon.ico"))
            }
            macOS {
                bundleID = "com.rix.mugenx"
                infoPlist {
                    extraKeysRawXml = """
                        <key>CFBundleURLTypes</key>
                        <array><dict>
                            <key>CFBundleURLName</key><string>com.rix.mugenx</string>
                            <key>CFBundleURLSchemes</key><array><string>mugenx</string><string>composestream</string></array>
                        </dict></array>
                    """.trimIndent()
                }
                packageVersion = appVersion.takeUnless { it.startsWith("0.") } ?: "1.0.$appVersionCode"
                iconFile.set(project.file("icons/icon.icns"))
            }
        }
    }
}
