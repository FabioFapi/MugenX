plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

/*
 * Settings (multiplatform DataStore), JSON and HTTP. Common code talks HTTP through a Ktor
 * HttpClient; on both platforms it runs on the app's OkHttp client (DNS-over-HTTPS, logging),
 * which is also handed to plugins and to the Android video player.
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.core.network"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(project(":core:resources"))
            api(project(":core:common"))
            api(libs.kotlinx.serialization.json)
            api(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            api(libs.androidx.datastore.preferences.core)
            implementation(project.dependencies.platform(libs.koin.bom))
            api(libs.koin.core)
        }
        androidMain.dependencies {
            api(libs.okhttp)
            implementation(libs.okhttp.logging.interceptor)
            implementation(libs.okhttp.dnsoverhttps)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.androidx.datastore.preferences)
            implementation(libs.koin.android)
        }
        getByName("desktopMain").dependencies {
            api(libs.okhttp)
            implementation(libs.okhttp.logging.interceptor)
            implementation(libs.okhttp.dnsoverhttps)
            implementation(libs.ktor.client.okhttp)
        }
        getByName("desktopTest").dependencies {
            implementation(kotlin("test"))
        }
    }
}
