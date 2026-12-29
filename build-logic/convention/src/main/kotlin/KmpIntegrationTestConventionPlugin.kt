import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryExtension
import com.thekalpeshpawar.documentscanner.convention.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/** Runs the shared tests of a KMP module on Android devices too; `*IntegrationTest` classes skip the Android host JVM. */
class KmpIntegrationTestConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            extensions.configure<KotlinMultiplatformExtension> {
                extensions.configure<KotlinMultiplatformAndroidLibraryExtension> {
                    withDeviceTestBuilder {
                        sourceSetTreeName = "test"
                    }.configure {
                        instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                    }
                }
            }

            tasks.withType<Test>().matching { it.name == "testAndroidHostTest" }.configureEach {
                filter {
                    excludeTestsMatching("*IntegrationTest")
                    isFailOnNoMatchingTests = false
                }
            }

            dependencies {
                "commonTestImplementation"(libs.findLibrary("kotlinx-coroutines-test").get())
                "androidDeviceTestImplementation"(libs.findLibrary("androidx-test-core").get())
                "androidDeviceTestImplementation"(libs.findLibrary("androidx-test-runner").get())
            }
        }
    }
}
