plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

/*
 * App texts as Compose Multiplatform resources (src/commonMain/composeResources/values[-it]/strings.xml),
 * exposed through the generated com.rix.mugenx.core.resources.Res class, plus UiText.
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.core.resources"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
        androidResources { enable = true }
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(project(":core:common"))
            api(libs.cmp.runtime)
            api(libs.cmp.components.resources)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.rix.mugenx.core.resources"
    generateResClass = always
}
