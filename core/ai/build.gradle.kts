import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
}

kotlin {
    android {
        namespace = "de.jackbeback.pocketquest.core.ai"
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
            baseName = "CoreAi"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            // doc01: :core:ai is a consumer of the resolver, not a special case inside it —
            // canPerform/preview are its whole surface. api, not implementation: AiDecision
            // exposes ActionId/ActionCtx (core:model types) directly in its own public API.
            api(projects.core.rules)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

