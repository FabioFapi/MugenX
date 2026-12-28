plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

/*
 * Small platform abstractions shared by every module: wall-clock time, logging, number and date
 * formatting in the current locale, text normalization, the app's storage directories and which
 * platform the app runs on. Each expect has an Android and a desktop (JVM) actual.
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.core.common"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.okio)
            api(libs.kotlinx.datetime)
        }
        androidMain.dependencies {
            api(libs.kotlinx.coroutines.android)
        }
        getByName("desktopMain").dependencies {
            api(libs.kotlinx.coroutines.swing)
            implementation(libs.dbus.java.core)
            implementation(libs.dbus.java.transport.unixsocket)
        }
    }
}
