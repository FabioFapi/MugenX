import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

/*
 * Android application (phones, tablets, Android TV). The UI and logic live in the shared
 * multiplatform modules (:app and below); this module only holds the Activity, the Application,
 * the manifest, launcher resources and signing.
 */

val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

fun localProp(name: String): String? = localProps.getProperty("mugenx.$name") ?: localProps.getProperty("composestream.$name")

val updateUrl: String = providers.gradleProperty("mugenx.updateUrl").get()

val supabaseUrl: String = System.getenv("SUPABASE_URL") ?: localProp("supabaseUrl").orEmpty()
val supabaseKey: String = System.getenv("SUPABASE_KEY") ?: localProp("supabaseKey").orEmpty()

val roomsUrl: String = System.getenv("ROOMS_URL")
    ?: localProp("roomsUrl")
    ?: localProps.getProperty("ROOMS_URL").orEmpty()

val tmdbApiKey: String = (System.getenv("TMDB_API_KEY") ?: localProps.getProperty("tmdb.apiKey").orEmpty()).trim()

val malClientId: String = (System.getenv("MAL_CLIENT_ID") ?: localProps.getProperty("mal.clientId").orEmpty()).trim()
val simklClientId: String = (System.getenv("SIMKL_CLIENT_ID") ?: localProps.getProperty("simkl.clientId").orEmpty()).trim()
val googleClientId: String = (System.getenv("GOOGLE_CLIENT_ID") ?: localProps.getProperty("google.clientId").orEmpty()).trim()
val googleClientSecret: String = (System.getenv("GOOGLE_CLIENT_SECRET") ?: localProps.getProperty("google.clientSecret").orEmpty()).trim()

val signing: Map<String, String>? = run {
    System.getenv("SIGNING_STORE_FILE")?.let { file ->
        return@run mapOf(
            "storeFile" to file,
            "storePassword" to System.getenv("SIGNING_STORE_PASSWORD").orEmpty(),
            "keyAlias" to System.getenv("SIGNING_KEY_ALIAS").orEmpty(),
            "keyPassword" to System.getenv("SIGNING_KEY_PASSWORD").orEmpty(),
        )
    }
    val path = localProp("keystoreProperties") ?: return@run null
    val file = File(path).takeIf { it.exists() } ?: return@run null
    Properties().apply { file.inputStream().use { load(it) } }
        .let { p -> p.stringPropertyNames().associateWith { p.getProperty(it) } }
}

android {
    namespace = "com.rix.mugenx"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.rix.mugenx"
        minSdk = 26
        targetSdk = 37
        versionCode = providers.gradleProperty("mugenx.versionCode").get().toInt()
        versionName = providers.gradleProperty("mugenx.versionName").get()
        buildConfigField("String", "UPDATE_URL", "\"$updateUrl\"")
        buildConfigField("String", "ROOMS_URL", "\"${roomsUrl.trimEnd('/')}\"")
        buildConfigField("String", "SUPABASE_URL", "\"${supabaseUrl.trim().trimEnd('/')}\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${supabaseKey.trim()}\"")
        buildConfigField("String", "TMDB_API_KEY", "\"$tmdbApiKey\"")
        buildConfigField("String", "MAL_CLIENT_ID", "\"$malClientId\"")
        buildConfigField("String", "SIMKL_CLIENT_ID", "\"$simklClientId\"")
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"$googleClientId\"")
        buildConfigField("String", "GOOGLE_CLIENT_SECRET", "\"$googleClientSecret\"")
    }

    signingConfigs {
        if (signing != null) {
            create("release") {
                storeFile = file(signing.getValue("storeFile"))
                storePassword = signing["storePassword"]
                keyAlias = signing["keyAlias"]
                keyPassword = signing["keyPassword"]
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signing != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("META-INF/INDEX.LIST", "META-INF/io.netty.versions.properties")
    }
}

dependencies {
    implementation(project(":app"))
    implementation(project(":feature:widgets"))
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.media3.session)

    implementation(project.dependencies.platform(libs.koin.bom))
    implementation(libs.koin.android)
}
