package com.thekalpeshpawar.documentscanner.convention

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/** Configures the Android library target and the `desktop` JVM target of a KMP module. */
internal fun Project.configureKotlinMultiplatform() {
    extensions.configure<KotlinMultiplatformExtension> {
        jvmToolchain(17)

        extensions.configure<KotlinMultiplatformAndroidLibraryExtension> {
            compileSdk {
                version = release(intVersion("projectCompileSdkVersion")) {
                    minorApiLevel = intVersion("projectCompileSdkMinorVersion")
                }
            }
            minSdk = intVersion("projectMinSdkVersion")
            namespace = pathToPackageName()
            enableCoreLibraryDesugaring = true

            withHostTestBuilder {}.configure {}
        }

        jvm("desktop") {
            compilerOptions {
                jvmTarget.set(JvmTarget.JVM_17)
            }
        }

        applyDefaultHierarchyTemplate()

        compilerOptions {
            freeCompilerArgs.add("-Xexpect-actual-classes")
            freeCompilerArgs.add("-opt-in=kotlin.RequiresOptIn")
            freeCompilerArgs.add("-opt-in=kotlin.time.ExperimentalTime")
            freeCompilerArgs.add("-opt-in=kotlin.uuid.ExperimentalUuidApi")
        }
    }

    dependencies {
        "coreLibraryDesugaring"(libs.findLibrary("android-desugarJdkLibs").get())
    }
}
