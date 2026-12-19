// MYTHOS — Root Gradle Configuration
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

rootProject.name = "MYTHOS"

include(":app")
include(":core:model")
include(":core:designsystem")
include(":core:preferences")
include(":core:database")
include(":core:network")
include(":core:sources")
include(":core:player")
include(":core:casting")
include(":core:downloads")
