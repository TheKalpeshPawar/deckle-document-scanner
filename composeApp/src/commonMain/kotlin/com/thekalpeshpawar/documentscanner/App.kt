package com.thekalpeshpawar.documentscanner

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import com.thekalpeshpawar.documentscanner.feature.conflict.ConflictPrompt
import com.thekalpeshpawar.documentscanner.feature.crop.CropRoute
import com.thekalpeshpawar.documentscanner.feature.crop.cropGraph
import com.thekalpeshpawar.documentscanner.feature.editor.EditorRoute
import com.thekalpeshpawar.documentscanner.feature.editor.editorGraph
import com.thekalpeshpawar.documentscanner.feature.export.ExportRoute
import com.thekalpeshpawar.documentscanner.feature.export.exportGraph
import com.thekalpeshpawar.documentscanner.feature.library.LibraryRoute
import com.thekalpeshpawar.documentscanner.feature.library.libraryGraph
import com.thekalpeshpawar.documentscanner.feature.scan.ScanRoute
import com.thekalpeshpawar.documentscanner.feature.scan.scanGraph
import com.thekalpeshpawar.documentscanner.feature.search.SearchRoute
import com.thekalpeshpawar.documentscanner.feature.search.searchGraph
import com.thekalpeshpawar.documentscanner.feature.settings.ConsentRoot
import com.thekalpeshpawar.documentscanner.feature.settings.LicencesRoute
import com.thekalpeshpawar.documentscanner.feature.settings.SettingsRoute
import com.thekalpeshpawar.documentscanner.feature.settings.settingsGraph
import org.koin.compose.koinInject

/** Root composable shared by the Android and Desktop apps: the consent question until it is answered, then the screens. */
@Composable
fun App(settings: SettingsRepository = koinInject()) {
    val consent by remember { settings.telemetryConsent }.collectAsStateWithLifecycle(null)
    DocumentScannerTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = AppTheme.colors.background) {
            when (consent?.needsPrompt(TelemetryConsent.CURRENT_VERSION)) {
                null -> Unit
                true -> ConsentRoot()
                false -> {
                    AppScreens()
                    ConflictPrompt()
                }
            }
        }
    }
}

@Composable
private fun AppScreens() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = LibraryRoute) {
        libraryGraph(
            onScan = { navController.navigate(ScanRoute()) { launchSingleTop = true } },
            onOpen = { navController.navigate(EditorRoute(it.value)) { launchSingleTop = true } },
            onExport = { navController.navigate(ExportRoute(it.value)) { launchSingleTop = true } },
            onSettings = { navController.navigate(SettingsRoute) { launchSingleTop = true } },
            onSearch = { navController.navigate(SearchRoute) { launchSingleTop = true } },
        )
        searchGraph(
            onClose = { navController.popBackStack() },
            onOpen = { document, page ->
                navController.navigate(EditorRoute(document.value, page?.value)) { launchSingleTop = true }
            },
        )
        settingsGraph(
            onClose = { navController.popBackStack() },
            onOpenLicences = { navController.navigate(LicencesRoute) { launchSingleTop = true } },
        )
        scanGraph(
            onClose = { navController.popBackStack() },
            onDone = { document ->
                navController.popBackStack()
                navController.navigate(EditorRoute(document.value)) { launchSingleTop = true }
            },
            onOpenPage = { page, number -> navController.navigate(CropRoute(page.value, number)) { launchSingleTop = true } },
        )
        editorGraph(
            onClose = { navController.popBackStack() },
            onCrop = { page, number -> navController.navigate(CropRoute(page.value, number)) { launchSingleTop = true } },
            onAddPages = { navController.navigate(ScanRoute(it.value)) { launchSingleTop = true } },
            onExport = { navController.navigate(ExportRoute(it.value)) { launchSingleTop = true } },
        )
        exportGraph(onClose = { navController.popBackStack() })
        cropGraph(onClose = { navController.popBackStack() })
    }
}
