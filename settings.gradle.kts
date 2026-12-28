pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "MugenX"

include(
    ":androidApp",
    ":desktopApp",
    ":app",
    ":core:common",
    ":core:model",
    ":core:resources",
    ":core:provider-api",
    ":core:extension-compat",
    ":core:android-shim",
    ":core:network",
    ":core:database",
    ":core:data",
    ":core:player",
    ":core:watchparty",
    ":core:sync",
    ":core:ui",
    ":provider:archiveorg",
    ":feature:home",
    ":feature:search",
    ":feature:details",
    ":feature:person",
    ":feature:player",
    ":feature:library",
    ":feature:calendar",
    ":feature:downloads",
    ":feature:settings",
    ":feature:watchparty",
    ":feature:profiles",
    ":feature:widgets",
)
