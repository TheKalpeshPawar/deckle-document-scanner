import com.thekalpeshpawar.documentscanner.convention.ExportLicencesTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.register

/** Adds the task `exportLicences`, which lists the licences of the libraries that an app contains. */
class LicencesConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.tasks.register<ExportLicencesTask>("exportLicences") {
            group = "documentation"
            description = "Writes the licences of all libraries in this app for its settings screen."
            notCompatibleWithConfigurationCache("reads the dependencies of the project while it runs")
        }
    }
}
