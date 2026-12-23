plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

/*
 * Provider/plugin contract. The common API is platform-free; ProviderHttpClient and ProviderFile
 * are typealiases of okhttp3.OkHttpClient and java.io.File on both Android and desktop, so plugins
 * compiled against earlier (Android-only) versions keep the same binary signatures.
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.core.providerapi"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(project(":core:model"))
            implementation(libs.kotlinx.coroutines.core)
        }
        androidMain.dependencies {
            api(libs.okhttp)
        }
        getByName("desktopMain").dependencies {
            api(libs.okhttp)
        }
    }
}
