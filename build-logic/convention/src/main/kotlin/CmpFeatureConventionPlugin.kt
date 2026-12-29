import com.thekalpeshpawar.documentscanner.convention.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** Feature module with screens: Compose, navigation, ViewModels, Koin and the core modules that every screen uses. */
class CmpFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("documentscanner.cmp.library")
            }

            dependencies {
                listOf(":core:common", ":core:model", ":core:data", ":core:designsystem", ":core:ui").forEach {
                    "commonMainImplementation"(project(it))
                }
                "commonMainImplementation"(platform(libs.findLibrary("koin-bom").get()))
                "commonMainImplementation"(libs.findBundle("koin-common").get())
                "commonMainImplementation"(libs.findLibrary("jetbrains-compose-navigation").get())
                "commonMainImplementation"(libs.findLibrary("jetbrains-lifecycle-viewmodel-compose").get())
                "commonMainImplementation"(libs.findLibrary("jetbrains-lifecycle-runtime-compose").get())
                "commonTestImplementation"(libs.findLibrary("kotlinx-coroutines-test").get())
            }
        }
    }
}
