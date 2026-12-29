package com.thekalpeshpawar.documentscanner.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thekalpeshpawar.documentscanner.core.common.AppVersion
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.model.settings.SyncConnection
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.sync.DriveSync
import com.thekalpeshpawar.documentscanner.core.sync.SyncError
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.core.ui.toUiText
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Content of the Settings screen. */
data class SettingsState(
    /** The stored preferences, or null while they are loading. */
    val preferences: AppPreferences? = null,
    val sendsCrashReports: Boolean = false,
    /** Version of the app, for example "0.1.0 (1)". */
    val version: String = "",
    val drive: DriveState = DriveState(),
)

/** What the user changes on the Settings screen and in the consent question. */
sealed interface SettingsAction {
    data class OnFilterClick(val filter: PageFilter) : SettingsAction

    data class OnExportFormatClick(val format: ExportFormat) : SettingsAction

    data class OnSortOrderClick(val order: DocumentSortOrder) : SettingsAction

    data class OnSyncConnectionClick(val connection: SyncConnection) : SettingsAction

    data class OnDetectEdgesChange(val detectsEdges: Boolean) : SettingsAction

    /** The user allows or refuses crash reports. */
    data class OnCrashReportsChange(val isAllowed: Boolean) : SettingsAction

    /** Signs in to Google, for the first time or once more. */
    data object OnConnectClick : SettingsAction

    data object OnDisconnectClick : SettingsAction

    data object OnRefreshClick : SettingsAction

    data object OnSyncAllClick : SettingsAction
}

/** Shows the preferences and saves every change at once. */
class SettingsViewModel(
    private val settings: SettingsRepository,
    version: AppVersion,
    private val clock: Clock,
    private val timeZone: () -> TimeZone,
    private val sync: DriveSync,
) : ViewModel() {
    /** What the user does with the account, and how it ended. */
    private val driveWork = MutableStateFlow(DriveWork())

    private val drive: Flow<DriveState> =
        combine(sync.account, sync.status, sync.counts, sync.lastSync, driveWork) { account, status, counts, lastSync, work ->
            DriveState(
                email = account?.email,
                isConnecting = work.isConnecting,
                isSyncing = status.isSyncing,
                counts = counts,
                lastSync = lastSync?.toLocalDateTime(timeZone())?.let { "${it.date} ${it.time.toString().take(5)}" },
                needsSignIn = work.needsSignIn,
                error = work.error,
            )
        }

    val state: StateFlow<SettingsState> = combine(settings.appPreferences, settings.telemetryConsent, drive) { preferences, consent, drive ->
        SettingsState(
            preferences = preferences,
            sendsCrashReports = consent.allowsCrashReporting(TelemetryConsent.CURRENT_VERSION),
            version = version.text,
            drive = drive.copy(connection = preferences.syncConnection.takeIf { sync.canChooseConnection }),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsState(version = version.text))

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.OnFilterClick -> change { it.copy(defaultFilter = action.filter) }
            is SettingsAction.OnExportFormatClick -> change { it.copy(defaultExportFormat = action.format) }
            is SettingsAction.OnSortOrderClick -> change { it.copy(documentSortOrder = action.order) }
            is SettingsAction.OnSyncConnectionClick -> change { it.copy(syncConnection = action.connection) }
            is SettingsAction.OnDetectEdgesChange -> change { it.copy(detectsEdges = action.detectsEdges) }
            is SettingsAction.OnCrashReportsChange -> viewModelScope.launch {
                settings.setTelemetryConsent(TelemetryConsent(action.isAllowed, TelemetryConsent.CURRENT_VERSION, clock.now()))
            }
            SettingsAction.OnConnectClick -> connect()
            SettingsAction.OnDisconnectClick -> disconnect()
            SettingsAction.OnRefreshClick -> viewModelScope.launch { refresh() }
            SettingsAction.OnSyncAllClick -> viewModelScope.launch { sync.syncAll() }
        }
    }

    private fun connect() = whileConnecting {
        when (val result = sync.connect()) {
            is Result.Error -> driveWork.update { it.copy(error = result.error.toUiText()) }
            is Result.Success -> {
                driveWork.update { it.copy(isConnecting = false, needsSignIn = false) }
                refresh()
            }
        }
    }

    private fun disconnect() = whileConnecting {
        val result = sync.disconnect()
        driveWork.value = DriveWork(isConnecting = true, error = (result as? Result.Error)?.error?.toUiText())
    }

    private fun whileConnecting(work: suspend () -> Unit) {
        if (driveWork.value.isConnecting) return
        driveWork.update { it.copy(isConnecting = true, error = null) }
        viewModelScope.launch {
            try {
                work()
            } finally {
                driveWork.update { it.copy(isConnecting = false) }
            }
        }
    }

    private suspend fun refresh() {
        driveWork.update { it.copy(error = null) }
        val error = (sync.refresh() as? Result.Error)?.error
        driveWork.update { it.copy(error = error?.toUiText(), needsSignIn = error == SyncError.SIGN_IN_REQUIRED) }
    }

    private data class DriveWork(val isConnecting: Boolean = false, val needsSignIn: Boolean = false, val error: UiText? = null)

    private fun change(change: (AppPreferences) -> AppPreferences) {
        viewModelScope.launch { settings.updateAppPreferences(change) }
    }
}
