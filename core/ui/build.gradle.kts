plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

/*
 * Shared Compose UI: theme (Material 3 Expressive, material-kolor), components, Navigation 3
 * helpers and platform UI services (dynamic color, window size, back handling, file pickers).
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.core.ui"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(project(":core:resources"))
            api(project(":core:common"))
            implementation(project(":core:model"))
            api(libs.cmp.runtime)
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.ui.tooling.preview)
            api(libs.cmp.material3)
            api(libs.cmp.material3.adaptive)
            api(libs.cmp.material3.adaptive.layout)
            api(libs.cmp.material3.adaptive.navigation)
            api(libs.cmp.material3.adaptive.navigation.suite)
            api(libs.cmp.material.icons.extended)
            api(libs.coil.compose)
            implementation(libs.coil.network.okhttp)
            implementation(libs.material.kolor)
            api(libs.cmp.navigation3.ui)
            api(libs.cmp.lifecycle.viewmodel.compose)
            api(libs.cmp.lifecycle.runtime.compose)
            api(libs.cmp.lifecycle.viewmodel.navigation3)
        }
        androidMain.dependencies {
            api(libs.androidx.activity.compose)
            implementation(libs.play.services.code.scanner)
        }
        getByName("desktopMain").dependencies {
            api(compose.desktop.common)
            implementation(libs.dbus.java.core)
        }
        getByName("desktopTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.dbus.java.transport.unixsocket)
            @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
            implementation(compose.uiTest)
            implementation(compose.desktop.currentOs)
        }
    }
}
