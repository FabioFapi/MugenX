plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

/*
 * Data layer: repositories, providers and plugins, AniList/AniSkip, backups, background jobs and
 * in-app updates. Platform parts (plugin class loading, WorkManager/timers, notifications, backup
 * folder, package installer) live in androidMain and desktopMain.
 *
 * src/jvmShared holds the APK extension code that is the same on Android and desktop
 * (ApkSourceProvider…). It uses android.* and androidx.preference classes, which on desktop come
 * from core:android-shim, so it is a source folder of both leaf source sets rather than a shared
 * source set (which could not see android.* classes); a function it needs per platform is declared
 * with the same signature in each leaf (PreferenceScreens.android.kt / .desktop.kt).
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.core.data"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(project(":core:resources"))
            api(project(":core:common"))
            implementation(project(":core:model"))
            api(project(":core:provider-api"))
            api(project(":core:database"))
            api(project(":core:network"))
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.serialization.protobuf)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        getByName("desktopTest").dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        getByName("desktopMain") {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies {
                implementation(libs.dbus.java.core)
                implementation(libs.dbus.java.transport.unixsocket)
                implementation(project(":core:extension-compat"))
                implementation(libs.dex2jar)
                implementation(libs.apk.parser)
                implementation(libs.apksig)
                implementation(libs.asm)
            }
        }
        androidMain {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies {
                implementation(project(":core:extension-compat"))
                implementation(libs.work.runtime.ktx)
                implementation(libs.androidx.core.ktx)
                implementation(libs.koin.android)
            }
        }
    }
}
