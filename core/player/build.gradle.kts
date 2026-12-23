plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

/*
 * The app player and offline downloads. Common code (PlayerController, AppPlayerViewModel) works
 * on the AppPlayer interface; Android plays through Media3 ExoPlayer (Cast, MediaSession, download
 * service) and desktop through libmpv (JNA; bundled in the Windows and macOS builds, see desktopApp
 * prepareBundledMpv*; an installed libmpv on Linux), with VLC via vlcj as the fallback while it lasts.
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.core.player"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
        androidResources { enable = true }
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(project(":core:resources"))
            api(project(":core:common"))
            implementation(project(":core:provider-api"))
            implementation(project(":core:model"))
            implementation(project(":core:data"))
            implementation(project(":core:network"))
            implementation(libs.cmp.lifecycle.viewmodel)
            implementation(libs.kotlinx.serialization.json)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.koin.compose.viewmodel)
        }
        androidMain.dependencies {
            api(libs.media3.exoplayer)
            api(libs.media3.ui)
            api(libs.media3.session)
            implementation(libs.media3.exoplayer.hls)
            implementation(libs.media3.datasource.okhttp)
            api(libs.media3.database)
            implementation(libs.media3.exoplayer.workmanager)
            api(libs.media3.cast)
            implementation(libs.koin.android)
        }
        getByName("desktopMain").dependencies {
            api(libs.vlcj)
            implementation(libs.jna)
            implementation(libs.okhttp)
            implementation(libs.cmp.ui)
        }
        getByName("desktopTest").dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.skiko:skiko-awt-runtime-all:0.156.1")
        }
    }
}
