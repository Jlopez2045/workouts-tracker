pluginManagement {
    // build-logic is an *included build*: its convention plugins are available
    // to every module by id, and it compiles before the main build graph.
    includeBuild("build-logic")

    repositories {
        google {
            content {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Modules may not declare their own repositories. One place, one policy.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)

    repositories {
        google {
            content {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

// Lets modules be referenced as `projects.core.data` instead of `project(":core:data")`
// — compile-time checked, IDE-completable, refactor-safe.
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "android-base"

include(":app")
include(":core:alarm")
include(":core:data")
include(":core:database")
include(":core:designsystem")
include(":core:drive")
include(":core:health")
include(":core:model")
include(":core:observability")
include(":feature:dashboard")
include(":feature:exercises")
include(":feature:routines")
include(":feature:session")
include(":feature:settings")
include(":feature:notes")
