package com.thekalpeshpawar.documentscanner.convention

import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

/** The `libs` version catalog of the root project. */
val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

/** Reads an integer project setting from the version catalog, for example `projectMinSdkVersion`. */
internal fun Project.intVersion(name: String): Int =
    libs.findVersion(name).get().requiredVersion.toInt()

/** Base package of the app, for example `com.thekalpeshpawar.documentscanner`. */
internal val Project.basePackage: String
    get() = libs.findVersion("projectApplicationId").get().requiredVersion

/** Package derived from the module path, for example `com.thekalpeshpawar.documentscanner.core.common` for `:core:common`. */
fun Project.pathToPackageName(): String =
    basePackage + path.replace(':', '.').replace('-', '.').lowercase()
