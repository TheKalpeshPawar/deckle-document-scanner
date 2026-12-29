package com.thekalpeshpawar.documentscanner.core.data

import com.thekalpeshpawar.documentscanner.core.datastore.SettingsDataSource
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import kotlinx.coroutines.flow.Flow

/** The app preferences and crash-reporting consent of this device. */
interface SettingsRepository {
    val appPreferences: Flow<AppPreferences>

    val telemetryConsent: Flow<TelemetryConsent>

    /** Saves the result of applying [change] to the current preferences. */
    suspend fun updateAppPreferences(change: (AppPreferences) -> AppPreferences)

    /** Saves the user's answer to the consent question. */
    suspend fun setTelemetryConsent(consent: TelemetryConsent)
}

/** [SettingsRepository] backed by the preferences file. */
class DataStoreSettingsRepository(private val source: SettingsDataSource) : SettingsRepository {
    override val appPreferences: Flow<AppPreferences> = source.appPreferences

    override val telemetryConsent: Flow<TelemetryConsent> = source.telemetryConsent

    override suspend fun updateAppPreferences(change: (AppPreferences) -> AppPreferences) =
        source.updateAppPreferences(change)

    override suspend fun setTelemetryConsent(consent: TelemetryConsent) = source.setTelemetryConsent(consent)
}
