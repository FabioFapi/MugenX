plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

/*
 * Shared application layer: root composable, navigation shell (Navigation 3), root ViewModel and
 * the Koin module list. Used by :androidApp (Activity) and :desktopApp (window).
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.app"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(project(":core:ui"))
            api(project(":core:data"))
            api(project(":core:network"))
            api(project(":core:player"))
            api(project(":core:provider-api"))
            implementation(project(":core:model"))
            api(project(":feature:home"))
            api(project(":feature:search"))
            api(project(":feature:details"))
            api(project(":feature:person"))
            api(project(":feature:player"))
            api(project(":feature:library"))
            api(project(":feature:calendar"))
            api(project(":feature:downloads"))
            api(project(":feature:settings"))
            api(project(":feature:watchparty"))
            api(project(":feature:profiles"))
            api(project(":core:sync"))
            implementation(libs.kotlinx.serialization.json)
            api(project.dependencies.platform(libs.koin.bom))
            api(libs.koin.core)
            api(libs.koin.compose)
            api(libs.koin.compose.viewmodel)
        }
        val desktopTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.koin.test)
                @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
                implementation(compose.uiTest)
                implementation(compose.desktop.currentOs)
            }
        }
    }
}
