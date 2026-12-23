plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

/*
 * Watch party ("rooms"): several devices watch the same title together, driven by a host. The
 * devices talk through the Cloudflare Worker in proxy/rooms (WebSocket, one Durable Object per
 * room); only small JSON messages pass through it, each device plays the stream on its own.
 * See docs/WATCH_TOGETHER.md.
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.core.watchparty"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(project(":core:resources"))
            api(project(":core:common"))
            api(project(":core:model"))
            api(project(":core:player"))
            implementation(project(":core:provider-api"))
            implementation(project(":core:data"))
            implementation(project(":core:network"))
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        getByName("desktopTest").dependencies {
            implementation(project(":core:database"))
            implementation(libs.ktor.client.okhttp)
        }
    }
}
