package com.thekalpeshpawar.documentscanner.feature.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val FOLDER = "files/licences"

/** Licences whose text is part of the app. */
private val bundledTexts = setOf("Apache-2.0", "BSD-2-Clause", "BSD-3-Clause", "ISC", "LGPL-2.1-or-later", "MIT", "OFL-1.1")

/** Fonts and icons, which are not libraries of the build. */
private val artwork = listOf(LibraryLicences("IBM Plex", listOf("OFL-1.1")), LibraryLicences("Lucide", listOf("ISC")))

/** The licences of one group of libraries. */
@Serializable
data class LibraryLicences(
    /** Name of the group, for example "io.ktor". */
    val name: String,
    /** Short names of the licences, for example "Apache-2.0". */
    val licences: List<String>,
)

/** The licences of everything the app contains; [read] returns a file of the app's resources. */
class LicenceCatalog(private val read: suspend (path: String) -> ByteArray) {
    /** All libraries, fonts and icons, sorted by name. */
    suspend fun all(): List<LibraryLicences> {
        val libraries = Json.decodeFromString<List<LibraryLicences>>(read("$FOLDER.json").decodeToString())
        return (libraries + artwork).sortedBy { it.name.lowercase() }
    }

    /** True when the app contains the text of [licence]. */
    fun hasText(licence: String): Boolean = licence in bundledTexts

    /** The text of [licence], which must have one. */
    suspend fun text(licence: String): String = read("$FOLDER/$licence.txt").decodeToString()
}
