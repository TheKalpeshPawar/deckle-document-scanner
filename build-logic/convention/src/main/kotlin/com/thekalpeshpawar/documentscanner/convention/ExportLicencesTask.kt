package com.thekalpeshpawar.documentscanner.convention

import groovy.json.JsonOutput
import groovy.xml.XmlSlurper
import groovy.xml.slurpersupport.GPathResult
import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedArtifactResult
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.withArtifacts
import org.gradle.maven.MavenModule
import org.gradle.maven.MavenPomArtifact

/** Groups that offer several licences to choose from, of which the app uses the Apache licence. */
private val offeredUnderApache = setOf("org.bytedeco")

/** Writes the groups of all libraries in [configuration] with the names of their licences as JSON to [output]. */
abstract class ExportLicencesTask : DefaultTask() {
    /** Name of the configuration that holds the libraries of the app, for example `releaseRuntimeClasspath`. */
    @get:Input
    abstract val configuration: Property<String>

    /** Licences of native code and data that no library description names, by the name of the project. */
    @get:Input
    abstract val additional: MapProperty<String, String>

    @get:OutputFile
    abstract val output: RegularFileProperty

    @TaskAction
    fun export() {
        val libraries = project.configurations.getByName(configuration.get()).incoming.resolutionResult.allComponents
            .mapNotNull { it.id as? ModuleComponentIdentifier }
        val groups = libraries.groupBy { it.group }.toSortedMap().map { (group, modules) ->
            val all = modules.flatMap { licencesOf(it.group, it.module, it.version) }.distinct().sorted()
            val licences = if (group in offeredUnderApache) listOf("Apache-2.0") else all
            check(licences.isNotEmpty()) { "No licence is known for $group: ${modules.joinToString()}" }
            mapOf("name" to group, "licences" to licences)
        }
        val others = additional.get().map { (name, licence) -> mapOf("name" to name, "licences" to listOf(licence)) }
        output.get().asFile.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(groups + others)) + "\n")
    }

    /** The licences in the description of a library, or in the one of its parent. */
    private fun licencesOf(group: String, module: String, version: String): List<String> {
        val pom = pomOf(group, module, version)?.let { XmlSlurper(false, false).parse(it) } ?: return emptyList()
        val names = pom.children("licenses").flatMap { it.children("license") }.map { it.text("name") }.filter { it.isNotEmpty() }
        if (names.isNotEmpty()) return names.map(::shortName)
        val parent = pom.children("parent").firstOrNull() ?: return emptyList()
        return licencesOf(parent.text("groupId"), parent.text("artifactId"), parent.text("version"))
    }

    private fun pomOf(group: String, module: String, version: String): File? =
        project.dependencies.createArtifactResolutionQuery()
            .forModule(group, module, version)
            .withArtifacts(MavenModule::class, MavenPomArtifact::class)
            .execute().resolvedComponents
            .flatMap { it.getArtifacts(MavenPomArtifact::class.java) }
            .filterIsInstance<ResolvedArtifactResult>()
            .firstOrNull()?.file

    private fun GPathResult.children(name: String): List<GPathResult> =
        (getProperty(name) as GPathResult).map { it as GPathResult }

    private fun GPathResult.text(name: String): String = (getProperty(name) as GPathResult).text().trim()

    /** One name for the different spellings of a licence. */
    private fun shortName(name: String): String = when {
        name.contains("apache", ignoreCase = true) -> "Apache-2.0"
        name.equals("MIT", ignoreCase = true) || name.contains("MIT License", ignoreCase = true) -> "MIT"
        name.contains("BSD", ignoreCase = true) -> if ("2" in name) "BSD-2-Clause" else "BSD-3-Clause"
        else -> name
    }
}
