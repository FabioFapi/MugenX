plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

/*
 * Watch party UI: the room dialog (create, join, members, leave), the entry points (player top
 * bar button, Home button) and the root host that shows notices and starts the room's episode on
 * a guest. The logic lives in :core:watchparty.
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.feature.watchparty"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:ui"))
            api(project(":core:watchparty"))
            implementation(project(":core:player"))
            implementation(project(":core:model"))
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
