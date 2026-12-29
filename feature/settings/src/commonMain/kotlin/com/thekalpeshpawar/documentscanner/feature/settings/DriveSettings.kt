package com.thekalpeshpawar.documentscanner.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppDialog
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ButtonStyle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.GroupCard
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.model.settings.SyncConnection
import com.thekalpeshpawar.documentscanner.core.sync.SyncCounts
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.core.ui.toGroupedString
import com.thekalpeshpawar.documentscanner.feature.settings.resources.Res
import com.thekalpeshpawar.documentscanner.feature.settings.resources.connect
import com.thekalpeshpawar.documentscanner.feature.settings.resources.disconnect
import com.thekalpeshpawar.documentscanner.feature.settings.resources.disconnect_body
import com.thekalpeshpawar.documentscanner.feature.settings.resources.disconnect_title
import com.thekalpeshpawar.documentscanner.feature.settings.resources.drive_counts
import com.thekalpeshpawar.documentscanner.feature.settings.resources.drive_never
import com.thekalpeshpawar.documentscanner.feature.settings.resources.drive_synced
import com.thekalpeshpawar.documentscanner.feature.settings.resources.google_drive
import com.thekalpeshpawar.documentscanner.feature.settings.resources.not_connected
import com.thekalpeshpawar.documentscanner.feature.settings.resources.not_connected_body
import com.thekalpeshpawar.documentscanner.feature.settings.resources.refresh
import com.thekalpeshpawar.documentscanner.feature.settings.resources.sign_in_again
import com.thekalpeshpawar.documentscanner.feature.settings.resources.stay_connected
import com.thekalpeshpawar.documentscanner.feature.settings.resources.sync_all
import com.thekalpeshpawar.documentscanner.feature.settings.resources.sync_over
import com.thekalpeshpawar.documentscanner.feature.settings.resources.wifi_and_mobile_data
import com.thekalpeshpawar.documentscanner.feature.settings.resources.wifi_only
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The Google Drive part of the settings. */
data class DriveState(
    /** Address of the connected account, or null. */
    val email: String? = null,
    /** True while the user signs in or the account is disconnected. */
    val isConnecting: Boolean = false,
    val isSyncing: Boolean = false,
    val counts: SyncCounts = SyncCounts(),
    /** Date and time of the last sync, for example "2026-12-28 09:14", or null. */
    val lastSync: String? = null,
    /** True when Google no longer accepts the sign-in. */
    val needsSignIn: Boolean = false,
    /** The connections that are used for the sync, or null when there is nothing to choose. */
    val connection: SyncConnection? = null,
    /** Why the last action failed, or null. */
    val error: UiText? = null,
)

private val SyncConnection.label: StringResource
    get() = when (this) {
        SyncConnection.WIFI -> Res.string.wifi_only
        SyncConnection.WIFI_AND_MOBILE_DATA -> Res.string.wifi_and_mobile_data
    }

/** Connects a Google account, or shows the connected one with the state of its sync. */
@Composable
internal fun DriveSettings(state: DriveState, onAction: (SettingsAction) -> Unit) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    GroupCard(title = stringResource(Res.string.google_drive)) {
        Column(
            modifier = Modifier.padding(start = AppSpacing.lg, end = AppSpacing.lg, top = AppSpacing.sm, bottom = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Text(
                text = state.email ?: stringResource(Res.string.not_connected),
                color = AppTheme.colors.onSurface,
                style = AppTheme.typography.titleSmall,
            )
            if (state.email == null) {
                Note(stringResource(Res.string.not_connected_body))
            } else {
                val counts = state.counts
                Note(stringResource(Res.string.drive_counts, counts.onDrive.toGroupedString(), counts.unsynced.toGroupedString()))
                Note(state.lastSync?.let { stringResource(Res.string.drive_synced, it) } ?: stringResource(Res.string.drive_never))
            }
            state.error?.let { Text(it.asString(), color = AppTheme.colors.error, style = AppTheme.typography.bodySmall) }
            DriveButtons(state, onAction, onDisconnect = { isAsking = true })
        }
        if (state.email != null && state.connection != null) {
            RowDivider()
            ChoiceRow(
                title = stringResource(Res.string.sync_over),
                options = SyncConnection.entries,
                selected = state.connection,
                label = { stringResource(it.label) },
                onSelect = { onAction(SettingsAction.OnSyncConnectionClick(it)) },
            )
        }
    }
    if (isAsking && state.email != null) {
        AppDialog(
            title = stringResource(Res.string.disconnect_title, state.email),
            body = stringResource(Res.string.disconnect_body),
            confirmLabel = stringResource(Res.string.disconnect),
            onConfirm = {
                isAsking = false
                onAction(SettingsAction.OnDisconnectClick)
            },
            dismissLabel = stringResource(Res.string.stay_connected),
            onDismiss = { isAsking = false },
        )
    }
}

@Composable
private fun Note(text: String) = Text(text, color = AppTheme.colors.onSurfaceVariant, style = AppTheme.typography.bodySmall)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DriveButtons(state: DriveState, onAction: (SettingsAction) -> Unit, onDisconnect: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        if (state.email == null || state.needsSignIn) {
            AppButton(
                text = stringResource(if (state.email == null) Res.string.connect else Res.string.sign_in_again),
                onClick = { onAction(SettingsAction.OnConnectClick) },
                icon = AppIcons.Cloud,
                loading = state.isConnecting,
            )
        }
        if (state.email != null) {
            if (!state.needsSignIn) {
                AppButton(
                    text = stringResource(Res.string.refresh),
                    onClick = { onAction(SettingsAction.OnRefreshClick) },
                    style = ButtonStyle.OUTLINE,
                    icon = AppIcons.RefreshCw,
                    loading = state.isSyncing,
                )
                if (state.counts.unsynced > 0) {
                    AppButton(
                        text = stringResource(Res.string.sync_all, state.counts.unsynced.toGroupedString()),
                        onClick = { onAction(SettingsAction.OnSyncAllClick) },
                        style = ButtonStyle.OUTLINE,
                    )
                }
            }
            AppButton(stringResource(Res.string.disconnect), onDisconnect, style = ButtonStyle.TEXT, enabled = !state.isConnecting)
        }
    }
}

@Preview(name = "Not connected")
@Composable
private fun NotConnectedPreview() = PreviewSurface { DriveSettings(DriveState()) {} }

@Preview(name = "Connected, dark")
@Composable
private fun ConnectedPreview() = PreviewSurface(darkTheme = true) {
    DriveSettings(DriveState("name@gmail.com", counts = SyncCounts(14, 4), lastSync = "2026-12-28 09:14", connection = SyncConnection.WIFI)) {}
}
