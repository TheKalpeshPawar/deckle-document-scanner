package com.thekalpeshpawar.documentscanner.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import assertk.assertThat
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.model.settings.SyncConnection
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.SYSTEM

class SettingsDataSourceTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "settings-${Uuid.random()}"
    private val file = folder / "test.preferences_pb"

    @AfterTest
    fun deleteFolder() = FileSystem.SYSTEM.deleteRecursively(folder)

    @Test
    fun freshInstallHasDefaults() = runTest {
        val settings = SettingsDataSource(store(backgroundScope))
        assertThat(settings.appPreferences.first()).isEqualTo(AppPreferences())
        assertThat(settings.telemetryConsent.first()).isEqualTo(TelemetryConsent())
    }

    @Test
    fun savedValuesAreReadBack() = runTest {
        val settings = SettingsDataSource(store(backgroundScope))
        val preferences = AppPreferences(
            PageFilter.SHARPEN,
            ExportFormat.IMAGES,
            DocumentSortOrder.NAME_ASC,
            detectsEdges = false,
            syncConnection = SyncConnection.WIFI_AND_MOBILE_DATA,
        )
        val consent = TelemetryConsent(true, 2, Instant.fromEpochMilliseconds(1_798_000_000_123))
        settings.updateAppPreferences { preferences }
        settings.setTelemetryConsent(consent)
        assertThat(settings.appPreferences.first()).isEqualTo(preferences)
        assertThat(settings.telemetryConsent.first()).isEqualTo(consent)
    }

    @Test
    fun unknownStoredFilterFallsBackToDefault() = runTest {
        val store = store(backgroundScope)
        store.edit { it[stringPreferencesKey("default_filter")] = "SEPIA" }
        assertThat(SettingsDataSource(store).appPreferences.first()).isEqualTo(AppPreferences())
    }

    private fun store(scope: CoroutineScope) =
        PreferenceDataStoreFactory.createWithPath(scope = scope, produceFile = { file })
}
