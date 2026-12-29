import androidx.room3.gradle.RoomExtension
import com.thekalpeshpawar.documentscanner.convention.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Adds Room with the bundled SQLite driver and integration tests to a KMP library module. */
class RoomConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("documentscanner.kmp.integration.test")
                apply("com.google.devtools.ksp")
                apply("androidx.room3")
            }

            extensions.configure<RoomExtension> {
                schemaDirectory("$projectDir/schemas")
            }

            dependencies {
                "commonMainApi"(libs.findLibrary("androidx-room3-runtime").get())
                "commonMainImplementation"(libs.findLibrary("androidx-sqlite-bundled").get())
                "kspAndroid"(libs.findLibrary("androidx-room3-compiler").get())
                "kspDesktop"(libs.findLibrary("androidx-room3-compiler").get())
            }
        }
    }
}
