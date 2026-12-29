package com.thekalpeshpawar.documentscanner.core.data.di

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.data.CloudEntryRepository
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.SearchRepository
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.database.DocumentScannerDatabase
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import java.nio.file.Files
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class DataModuleTest {
    @Test
    fun repositoriesOpenTheirFilesInTheAppFolders() = runTest {
        val home = Files.createTempDirectory("documentscanner").toFile()
        val directories = AppDirectories("Linux", home) { null }
        val koin = koinApplication {
            modules(
                dataModule,
                module {
                    single { directories }
                    single<DispatcherProvider> { DefaultDispatcherProvider() }
                },
            )
        }.koin
        assertThat(koin.get<DocumentRepository>().observeDocuments(DocumentSortOrder.NAME_ASC).first()).isEmpty()
        assertThat(koin.get<SearchRepository>().search("a").first()).isEmpty()
        assertThat(koin.get<CloudEntryRepository>().entries.first()).isEmpty()
        val settings = koin.get<SettingsRepository>()
        settings.updateAppPreferences { it.copy(documentSortOrder = DocumentSortOrder.NAME_ASC) }
        assertThat(settings.appPreferences.first()).isEqualTo(AppPreferences(documentSortOrder = DocumentSortOrder.NAME_ASC))
        assertThat(directories.data.resolve("documents.db").exists()).isTrue()
        assertThat(directories.config.resolve("settings.preferences_pb").exists()).isTrue()
        koin.get<DocumentScannerDatabase>().close()
        home.deleteRecursively()
    }
}
