package com.thekalpeshpawar.documentscanner.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Stores the app preferences and the telemetry consent of this device. */
class SettingsDataSource(private val store: DataStore<Preferences>) {
    /** The app preferences, with defaults for values never saved. */
    val appPreferences: Flow<AppPreferences> = store.data.map { it.toAppPreferences() }.distinctUntilChanged()

    /** The telemetry consent; undecided until the user has answered. */
    val telemetryConsent: Flow<TelemetryConsent> = store.data.map { it.toTelemetryConsent() }.distinctUntilChanged()

    /** Saves the result of applying [change] to the current preferences. */
    suspend fun updateAppPreferences(change: (AppPreferences) -> AppPreferences) {
        store.edit { stored ->
            val changed = change(stored.toAppPreferences())
            stored[DEFAULT_FILTER] = changed.defaultFilter.name
            stored[DEFAULT_EXPORT_FORMAT] = changed.defaultExportFormat.name
            stored[DOCUMENT_SORT_ORDER] = changed.documentSortOrder.name
            stored[DETECTS_EDGES] = changed.detectsEdges
            stored[SYNC_CONNECTION] = changed.syncConnection.name
        }
    }

    /** Saves the user's answer to the consent question. */
    suspend fun setTelemetryConsent(consent: TelemetryConsent) {
        store.edit { stored ->
            stored[CRASH_REPORTING_ENABLED] = consent.crashReportingEnabled
            stored[CONSENT_VERSION] = consent.consentVersion
            val decidedAt = consent.decidedAt
            if (decidedAt == null) stored.remove(CONSENT_DECIDED_AT) else stored[CONSENT_DECIDED_AT] = decidedAt.toEpochMilliseconds()
        }
    }

    private fun Preferences.toAppPreferences(): AppPreferences {
        val defaults = AppPreferences()
        return AppPreferences(
            defaultFilter = enumValue(DEFAULT_FILTER, defaults.defaultFilter),
            defaultExportFormat = enumValue(DEFAULT_EXPORT_FORMAT, defaults.defaultExportFormat),
            documentSortOrder = enumValue(DOCUMENT_SORT_ORDER, defaults.documentSortOrder),
            detectsEdges = this[DETECTS_EDGES] ?: defaults.detectsEdges,
            syncConnection = enumValue(SYNC_CONNECTION, defaults.syncConnection),
        )
    }

    private fun Preferences.toTelemetryConsent() = TelemetryConsent(
        crashReportingEnabled = this[CRASH_REPORTING_ENABLED] ?: false,
        consentVersion = this[CONSENT_VERSION] ?: 0,
        decidedAt = this[CONSENT_DECIDED_AT]?.let(Instant::fromEpochMilliseconds),
    )

    private inline fun <reified T : Enum<T>> Preferences.enumValue(key: Preferences.Key<String>, default: T): T =
        enumValues<T>().find { it.name == this[key] } ?: default

    private companion object {
        val DEFAULT_FILTER = stringPreferencesKey("default_filter")
        val DEFAULT_EXPORT_FORMAT = stringPreferencesKey("default_export_format")
        val DOCUMENT_SORT_ORDER = stringPreferencesKey("document_sort_order")
        val DETECTS_EDGES = booleanPreferencesKey("detects_edges")
        val SYNC_CONNECTION = stringPreferencesKey("sync_connection")
        val CRASH_REPORTING_ENABLED = booleanPreferencesKey("crash_reporting_enabled")
        val CONSENT_VERSION = intPreferencesKey("consent_version")
        val CONSENT_DECIDED_AT = longPreferencesKey("consent_decided_at")
    }
}
