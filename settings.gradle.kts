rootProject.name = "PocketQuest"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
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