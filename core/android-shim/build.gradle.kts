plugins {
    `java-library`
}

/*
 * Desktop only: the Android framework classes that APK anime extensions (and core:extension-compat,
 * which mirrors their extension library) use, reimplemented on the JVM under the same names, so the
 * extensions, converted from dex to JVM bytecode, link against them. Members match android.jar,
 * which the extensions are compiled against, and only the ones extensions use are present: a
 * missing class or member makes only the source that reaches it fail.
 *
 * Settings (SharedPreferences) are JSON files and cookies (CookieManager) one JSON file, in the
 * folder given to com.rix.mugenx.androidshim.AndroidShim.init.
 */

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api(libs.okhttp)
    api(libs.org.json)
}
