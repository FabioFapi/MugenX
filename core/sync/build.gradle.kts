plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

/*
 * Cloud sync on the user's own Supabase project, WebDAV server or Google Drive ("bring your own
 * server", like the rooms Worker). On WebDAV and Drive every device writes one file and merges the others'. On Supabase:
 * email/password accounts (several, also on different projects, with switching) and sync of the
 * local data (library, progress, history, settings, repositories, plugins…) through one table
 * protected by row level security. Talks to Supabase's REST APIs (Auth and PostgREST) with the
 * app's Ktor client. tv/ is the sign-in of a TV from the phone, through a QR code; its sockets and
 * encryption are the same on Android and desktop: src/jvmShared is a source folder of both. See docs/CLOUD_SYNC.md and proxy/supabase/schema.sql.
 */

kotlin {
    androidLibrary {
        namespace = "com.rix.mugenx.core.sync"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(project(":core:resources"))
            api(project(":core:common"))
            implementation(project(":core:model"))
            implementation(project(":core:database"))
            implementation(project(":core:data"))
            implementation(project(":core:network"))
            implementation(libs.ktor.client.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
        }
        androidMain {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies { implementation(libs.zxing.core) }
        }
        getByName("desktopMain") {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies { implementation(libs.zxing.core) }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
