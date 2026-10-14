import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.serialization)
}

kotlin {
    android {
        namespace = "de.jackbeback.pocketquest.core.meta"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilations.configureEach {
            compileTaskProvider.configure { compilerOptions.jvmTarget.set(JvmTarget.JVM_11) }
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "CoreMeta"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            // docs/10-game-loop.md: Meta "knows nothing about a GameState" — depends on :core:model
            // only (ArchetypeId, Equipment), same minimal-dependency rule as :core:rules. Never
            // :core:rules/:core:run — a sibling, not a parent (docs/10-game-loop.md).
            implementation(projects.core.model)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

