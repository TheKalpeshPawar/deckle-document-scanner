package com.thekalpeshpawar.documentscanner.feature.settings

import assertk.assertThat
import assertk.assertions.containsOnly
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import java.io.File
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

/** Checks the licence files of both apps in the source folders. */
class LicenceFilesTest {
    /** Licences without a bundled text. */
    private val withoutText = setOf("Android Software Development Kit License", "ML Kit Terms of Service")

    private fun catalog(platform: String) = LicenceCatalog { path ->
        listOf(platform, "commonMain").map { File("src/$it/composeResources/$path") }.first { it.exists() }.readBytes()
    }

    @Test
    fun everyLibraryHasALicenceWithAText() = runTest {
        listOf("androidMain", "desktopMain").forEach { platform ->
            val catalog = catalog(platform)
            val libraries = catalog.all()
            assertThat(libraries.size, platform).isGreaterThan(40)
            assertThat(libraries.map { it.name }).isEqualTo(libraries.map { it.name }.distinct())
            assertThat(libraries.filter { it.licences.isEmpty() }, platform).isEqualTo(emptyList())
            val licences = libraries.flatMap { it.licences }.toSet()
            licences.filter(catalog::hasText).forEach { assertThat(catalog.text(it).length, it).isGreaterThan(500) }
            assertThat((licences.filterNot(catalog::hasText) + withoutText).toSet(), platform).containsOnly(*withoutText.toTypedArray())
        }
    }
}
