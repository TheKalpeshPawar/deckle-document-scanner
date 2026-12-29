import com.android.build.api.dsl.ApplicationExtension
import com.thekalpeshpawar.documentscanner.convention.intVersion
import com.thekalpeshpawar.documentscanner.convention.libs
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** The thin `:androidApp` shell: application id, SDK levels, Compose and desugaring. */
class AndroidApplicationComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("com.android.application")
                apply("org.jetbrains.kotlin.plugin.compose")
            }

            val applicationId = libs.findVersion("projectApplicationId").get().requiredVersion

            extensions.configure<ApplicationExtension> {
                namespace = applicationId
                compileSdk {
                    version = release(intVersion("projectCompileSdkVersion")) {
                        minorApiLevel = intVersion("projectCompileSdkMinorVersion")
                    }
                }

                defaultConfig {
                    this.applicationId = applicationId
                    minSdk = intVersion("projectMinSdkVersion")
                    targetSdk = intVersion("projectTargetSdkVersion")
                    versionCode = intVersion("projectVersionCode")
                    versionName = libs.findVersion("projectVersionName").get().requiredVersion
                }

                buildFeatures {
                    compose = true
                }

                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                    isCoreLibraryDesugaringEnabled = true
                }

                packaging {
                    resources {
                        excludes += "/META-INF/{AL2.0,LGPL2.1}"
                    }
                    jniLibs {
                        useLegacyPackaging = false
                    }
                }
            }

            dependencies {
                "coreLibraryDesugaring"(libs.findLibrary("android-desugarJdkLibs").get())
                "debugImplementation"(libs.findLibrary("androidx-compose-ui-tooling").get())
            }
        }
    }
}
