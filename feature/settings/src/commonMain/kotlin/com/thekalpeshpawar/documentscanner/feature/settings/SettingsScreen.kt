package com.thekalpeshpawar.documentscanner.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppIconButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppTopBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.GroupCard
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SettingRow
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SwitchRow
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.ui.label
import com.thekalpeshpawar.documentscanner.feature.settings.resources.Res
import com.thekalpeshpawar.documentscanner.feature.settings.resources.about
import com.thekalpeshpawar.documentscanner.feature.settings.resources.crash_reports
import com.thekalpeshpawar.documentscanner.feature.settings.resources.crash_reports_note
import com.thekalpeshpawar.documentscanner.feature.settings.resources.default_export_format
import com.thekalpeshpawar.documentscanner.feature.settings.resources.default_filter
import com.thekalpeshpawar.documentscanner.feature.settings.resources.default_filter_note
import com.thekalpeshpawar.documentscanner.feature.settings.resources.detect_edges
import com.thekalpeshpawar.documentscanner.feature.settings.resources.detect_edges_note
import com.thekalpeshpawar.documentscanner.feature.settings.resources.documents
import com.thekalpeshpawar.documentscanner.feature.settings.resources.format_images
import com.thekalpeshpawar.documentscanner.feature.settings.resources.format_pdf
import com.thekalpeshpawar.documentscanner.feature.settings.resources.go_back
import com.thekalpeshpawar.documentscanner.feature.settings.resources.licences
import com.thekalpeshpawar.documentscanner.feature.settings.resources.privacy
import com.thekalpeshpawar.documentscanner.feature.settings.resources.settings
import com.thekalpeshpawar.documentscanner.feature.settings.resources.sort_documents_by
import com.thekalpeshpawar.documentscanner.feature.settings.resources.sort_last_modified
import com.thekalpeshpawar.documentscanner.feature.settings.resources.sort_name
import com.thekalpeshpawar.documentscanner.feature.settings.resources.version
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Widest the content becomes on large windows. */
internal val CONTENT_WIDTH = 640.dp

private val ExportFormat.label: StringResource
    get() = when (this) {
        ExportFormat.PDF -> Res.string.format_pdf
        ExportFormat.IMAGES -> Res.string.format_images
    }

private val DocumentSortOrder.label: StringResource
    get() = when (this) {
        DocumentSortOrder.LAST_MODIFIED_DESC -> Res.string.sort_last_modified
        DocumentSortOrder.NAME_ASC -> Res.string.sort_name
    }

/** Connects the Settings screen to its ViewModel. */
@Composable
fun SettingsRoot(onClose: () -> Unit, onOpenLicences: () -> Unit, viewModel: SettingsViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(state, viewModel::onAction, onClose, onOpenLicences)
}

/** Preferences, crash reports and information about the app. */
@Composable
fun SettingsScreen(state: SettingsState, onAction: (SettingsAction) -> Unit, onClose: () -> Unit, onOpenLicences: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = stringResource(Res.string.settings),
            navigationIcon = { AppIconButton(AppIcons.ArrowLeft, stringResource(Res.string.go_back), onClick = onClose) },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
            contentAlignment = Alignment.TopCenter,
        ) {
            val preferences = state.preferences ?: return@Box
            Column(
                modifier = Modifier.widthIn(max = CONTENT_WIDTH).padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
            ) {
                DriveSettings(state.drive, onAction)
                DocumentSettings(preferences, onAction)
                GroupCard(title = stringResource(Res.string.privacy)) {
                    SwitchRow(
                        title = stringResource(Res.string.crash_reports),
                        checked = state.sendsCrashReports,
                        onCheckedChange = { onAction(SettingsAction.OnCrashReportsChange(it)) },
                        description = stringResource(Res.string.crash_reports_note),
                    )
                }
                GroupCard(title = stringResource(Res.string.about)) {
                    SettingRow(title = stringResource(Res.string.version)) {
                        Text(state.version, color = AppTheme.colors.onSurfaceVariant, style = AppTheme.typography.data)
                    }
                    RowDivider()
                    SettingRow(title = stringResource(Res.string.licences), onClick = onOpenLicences) {
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = AppTheme.colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentSettings(preferences: AppPreferences, onAction: (SettingsAction) -> Unit) {
    GroupCard(title = stringResource(Res.string.documents)) {
        ChoiceRow(
            title = stringResource(Res.string.default_filter),
            options = PageFilter.entries,
            selected = preferences.defaultFilter,
            label = { stringResource(it.label) },
            onSelect = { onAction(SettingsAction.OnFilterClick(it)) },
            description = stringResource(Res.string.default_filter_note),
        )
        RowDivider()
        ChoiceRow(
            title = stringResource(Res.string.default_export_format),
            options = ExportFormat.entries,
            selected = preferences.defaultExportFormat,
            label = { stringResource(it.label) },
            onSelect = { onAction(SettingsAction.OnExportFormatClick(it)) },
        )
        RowDivider()
        ChoiceRow(
            title = stringResource(Res.string.sort_documents_by),
            options = DocumentSortOrder.entries,
            selected = preferences.documentSortOrder,
            label = { stringResource(it.label) },
            onSelect = { onAction(SettingsAction.OnSortOrderClick(it)) },
        )
        RowDivider()
        SwitchRow(
            title = stringResource(Res.string.detect_edges),
            checked = preferences.detectsEdges,
            onCheckedChange = { onAction(SettingsAction.OnDetectEdgesChange(it)) },
            description = stringResource(Res.string.detect_edges_note),
        )
    }
}

/** Row that shows the [selected] one of several [options] and opens a menu to change it. */
@Composable
internal fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    description: String? = null,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    SettingRow(title = title, description = description, onClick = { isMenuOpen = true }) {
        Box {
            Text(label(selected), color = AppTheme.colors.primary, style = AppTheme.typography.label)
            DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(label(option), style = AppTheme.typography.body) },
                        onClick = {
                            isMenuOpen = false
                            onSelect(option)
                        },
                        trailingIcon = {
                            if (option == selected) Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                        },
                    )
                }
            }
        }
    }
}

@Preview(name = "Settings", widthDp = 400, heightDp = 800)
@Composable
private fun SettingsPreview() = SampleSettings()

@Preview(name = "Settings, dark", widthDp = 400, heightDp = 800)
@Composable
private fun SettingsDarkPreview() = SampleSettings(darkTheme = true)

@Composable
private fun SampleSettings(darkTheme: Boolean = false) {
    DocumentScannerTheme(darkTheme = darkTheme) {
        Surface(color = AppTheme.colors.background) {
            SettingsScreen(SettingsState(AppPreferences(), version = "0.1.0 (1)"), onAction = {}, onClose = {}, onOpenLicences = {})
        }
    }
}
