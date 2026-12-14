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
        maven("https://jitpack.io")
    }
}

rootProject.name = "AnimeFlowTV"

include(":app")

// Core modules
include(":core:model")
include(":core:network")
include(":core:database")
include(":core:scraper")
include(":core:player")
include(":core:danmaku")
include(":core:companion")
include(":core:ui")

// Feature modules
include(":feature:home")
include(":feature:schedule")
include(":feature:ranking")
include(":feature:search")
include(":feature:detail")
include(":feature:player")
include(":feature:sources")
include(":feature:profile")
include(":feature:community")
include(":feature:wallpaper")
include(":feature:downloads")
include(":feature:settings")
