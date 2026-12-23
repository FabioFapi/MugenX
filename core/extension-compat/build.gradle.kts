import org.jetbrains.kotlin.gradle.plugin.KotlinDependencyHandler

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

/*
 * The classes that APK anime extensions (the format of similar anime apps) are compiled against and
 * expect to find in the app that loads them. Package and class names, member signatures and default
 * arguments must match that format's extension library (versions 14, 16 and 17) exactly, because
 * extensions link against them by name; the bodies are this app's own. The libraries below are the
 * ones extensions declare as provided by the app, so they are exposed as api and kept whole by
 * R8 / ProGuard (androidApp/proguard-rules.pro, desktopApp/proguard-rules.pro).
 *
 * The same sources (src/jvmShared) are compiled for both targets: against android.jar on Android
 * and against core:android-shim on desktop, which provides the Android classes they use under the
 * same names. They are a source folder of both leaf source sets rather than a shared source set,
 * because a source set shared by Android and the JVM cannot see android.* classes.
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.core.extensioncompat"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
    jvm("desktop")

    sourceSets {
        val extensionLibraries: KotlinDependencyHandler.() -> Unit = {
            api(libs.okhttp)
            api(libs.jsoup)
            api(libs.rxjava1)
            api(libs.nanohttpd)
            api(libs.injekt.core.get().toString()) {
                exclude(group = "junit")
                exclude(group = "ch.qos.logback")
                exclude(group = "org.jetbrains.kotlin", module = "kotlin-test")
            }
            api(libs.kotlinx.serialization.json)
            api(libs.kotlinx.serialization.json.okio)
            api(libs.kotlinx.serialization.protobuf)
            api(libs.kotlinx.coroutines.core)
        }
        androidMain {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies {
                extensionLibraries()
                api(libs.androidx.preference.ktx)
                api(libs.kotlinx.coroutines.android)
            }
        }
        getByName("desktopMain") {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies {
                extensionLibraries()
                api(project(":core:android-shim"))
            }
        }
    }
}
