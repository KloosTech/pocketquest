rootProject.name = "PocketQuest"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        // Kompound is not on Maven Central past 0.1.0-alpha03, and :kompound-graph needs a newer build —
        // resolved from Maven Local until a release with the graph is published (docs/64). Scoped to tech.kloos.
        mavenLocal { mavenContent { includeGroupAndSubgroups("tech.kloos") } }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    // Auto-provisions the JetBrains Runtime (JBR) that Compose Hot Reload's :designer:hotRun
    // task needs for enhanced class redefinition — without this, JBR must be installed manually.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        // Kompound is not on Maven Central past 0.1.0-alpha03, and :kompound-graph needs a newer build —
        // resolved from Maven Local until a release with the graph is published (docs/64). Scoped to tech.kloos.
        mavenLocal { mavenContent { includeGroupAndSubgroups("tech.kloos") } }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

include(":core:model")
include(":core:rules")
include(":core:content")
include(":core:ai")
include(":core:meta")
include(":core:run")
include(":core:progression")
include(":data")
include(":ui")
include(":app")
include(":androidApp")
include(":designer")