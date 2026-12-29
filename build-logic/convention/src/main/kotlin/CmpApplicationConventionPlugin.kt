import com.thekalpeshpawar.documentscanner.convention.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** The shared `:composeApp` module: Compose UI, navigation and Koin wiring for both apps. */
class CmpApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("documentscanner.cmp.library")
            }

            dependencies {
                "commonMainImplementation"(platform(libs.findLibrary("koin-bom").get()))
                "commonMainImplementation"(libs.findBundle("koin-common").get())
                "commonMainImplementation"(libs.findLibrary("jetbrains-compose-navigation").get())
                "commonMainImplementation"(libs.findLibrary("jetbrains-lifecycle-viewmodel-compose").get())
                "commonMainImplementation"(libs.findLibrary("jetbrains-lifecycle-runtime-compose").get())
            }
        }
    }
}
