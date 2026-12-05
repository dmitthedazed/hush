pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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

rootProject.name = "Hush"
include(":app", ":link", ":wear", ":tv")
// Shared UI kit and the device-module contract; every brand is a module under devices/.
include(":ui", ":devices:api", ":devices:sony-core", ":devices:sony", ":devices:apple", ":devices:jabra")
// The list of brands, shared by the phone, TV and watch apps.
include(":devices:all")
// Wire protocols as plain Kotlin: frames, commands and parsers, tested on the JVM with no Android or UI.
include(":protocol:mdr", ":protocol:gnp")
// Driver-based brands: the shared driver contract, one wire protocol per brand, and the Android engine that runs any
// driver (connection, controller, demo). A brand under devices/ then only lists its models.
include(":protocol:headset", ":devices:kit")
include(":protocol:nothing", ":devices:nothing")
include(":protocol:galaxybuds", ":devices:samsung")
include(":protocol:freebuds", ":devices:huawei")
include(":protocol:heymelody", ":devices:oneplus")
include(":devices:oppo")
include(":devices:realme")
include(":protocol:gaia", ":devices:sennheiser")
include(":protocol:bmap", ":devices:bose")
include(":protocol:soundcore", ":devices:soundcore")
// Plugins: the API a plugin APK builds against, and the plugins that ship from this repository (each its own APK).
include(":plugin:api", ":plugins:coloros")
