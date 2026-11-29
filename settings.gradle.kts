rootProject.name = "FlowPulse"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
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
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

include(":core:domain")
include(":core:data")
include(":core:designsystem")
include(":core:platform")
include(":core:health")
include(":core:testing")
include(":feature:hydration")
include(":feature:flow-session")
include(":feature:rituals")
include(":feature:insights")
include(":feature:connector")
include(":shared")
include(":androidApp")
include(":androidWidgets")
include(":server")
include(":konsist-tests")
