plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

/*
 * The changelog and the privacy policy shown in About are the ones of the repository, packed as
 * resources of this module at build time.
 */
val appDocuments by tasks.registering(Sync::class) {
    from(rootProject.file("CHANGELOG.md")) { into("files") }
    from(rootProject.file("docs/privacy")) { into("files/privacy") }
    into(layout.buildDirectory.dir("appDocuments"))
}

compose.resources {
    packageOfResClass = "com.rix.mugenx.feature.settings.resources"
    generateResClass = always
    customDirectory("commonMain", layout.dir(appDocuments.map { it.destinationDir }))
}

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.feature.settings"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
        androidResources { enable = true }
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:ui"))
            implementation(project(":core:data"))
            implementation(project(":core:network"))
            implementation(project(":core:model"))
            implementation(project(":core:database"))
            implementation(project(":core:provider-api"))
            implementation(project(":core:player"))
            implementation(project(":feature:watchparty"))
            implementation(project(":core:sync"))
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
        }
        androidMain.dependencies {
            implementation(libs.androidx.appcompat)
            implementation(libs.androidx.fragment.ktx)
            implementation(libs.androidx.browser)
            implementation(libs.androidx.core.ktx)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        val desktopTest by getting {
            dependencies {
                implementation(kotlin("test"))
                @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
                implementation(compose.uiTest)
                implementation(compose.desktop.currentOs)
                implementation(libs.zxing.core)
            }
        }
    }
}
