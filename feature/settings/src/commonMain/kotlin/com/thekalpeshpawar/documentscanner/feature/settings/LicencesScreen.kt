package com.thekalpeshpawar.documentscanner.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppIconButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppTopBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ButtonStyle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SettingRow
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.feature.settings.resources.Res
import com.thekalpeshpawar.documentscanner.feature.settings.resources.close
import com.thekalpeshpawar.documentscanner.feature.settings.resources.go_back
import com.thekalpeshpawar.documentscanner.feature.settings.resources.licences
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Loads the list of licences, and the text of the one the user opens. */
@Composable
fun LicencesRoot(onClose: () -> Unit, catalog: LicenceCatalog = koinInject()) {
    val libraries by produceState(emptyList<LibraryLicences>()) { value = catalog.all() }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    LicencesScreen(libraries, onClose, onOpen = { library -> opened = library.licences.firstOrNull(catalog::hasText) })
    opened?.let { licence ->
        val text by produceState("", licence) { value = catalog.text(licence) }
        LicenceText(licence, text, onClose = { opened = null })
    }
}

/** The libraries, fonts and icons of the app with their licences. */
@Composable
fun LicencesScreen(libraries: List<LibraryLicences>, onClose: () -> Unit, onOpen: (LibraryLicences) -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = stringResource(Res.string.licences),
            navigationIcon = { AppIconButton(AppIcons.ArrowLeft, stringResource(Res.string.go_back), onClick = onClose) },
        )
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = CONTENT_WIDTH)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
                contentPadding = PaddingValues(vertical = AppSpacing.sm),
            ) {
                items(libraries, key = { it.name }) { library ->
                    SettingRow(title = library.name, description = library.licences.joinToString(), onClick = { onOpen(library) })
                    RowDivider()
                }
            }
        }
    }
}

/** The complete [text] of a licence. */
@Composable
private fun LicenceText(name: String, text: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { AppButton(stringResource(Res.string.close), onClose, style = ButtonStyle.TEXT) },
        title = { Text(name, style = AppTheme.typography.title) },
        text = {
            Text(text, Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), style = AppTheme.typography.dataSmall)
        },
        shape = AppShapes.large,
        containerColor = AppTheme.colors.surface,
        titleContentColor = AppTheme.colors.onSurface,
        textContentColor = AppTheme.colors.onSurface,
    )
}

@Preview(name = "Licences", widthDp = 400, heightDp = 800)
@Composable
private fun LicencesPreview() = DocumentScannerTheme(darkTheme = false) {
    Surface(color = AppTheme.colors.background) {
        LicencesScreen(listOf(LibraryLicences("IBM Plex", listOf("OFL-1.1")), LibraryLicences("io.ktor", listOf("Apache-2.0"))), {}, {})
    }
}
