plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.compiler)
}

/*
 * Home screen widgets, for Android only: what they show comes from core:data, where it is also
 * tested.
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.feature.widgets"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
        androidResources { enable = true }
    }

    sourceSets {
        androidMain.dependencies {
            implementation(project(":core:ui"))
            implementation(project(":core:data"))
            implementation(project(":core:model"))
            implementation(project(":core:network"))
            implementation(libs.androidx.glance.appwidget)
            implementation(libs.androidx.glance.material3)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.android)
        }
    }
}
