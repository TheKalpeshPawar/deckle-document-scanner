package com.thekalpeshpawar.documentscanner.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Route of the Settings screen. */
@Serializable
data object SettingsRoute

/** Route of the list of licences. */
@Serializable
data object LicencesRoute

/** Adds the Settings screen and the list of licences. */
fun NavGraphBuilder.settingsGraph(onClose: () -> Unit, onOpenLicences: () -> Unit) {
    composable<SettingsRoute> { SettingsRoot(onClose = onClose, onOpenLicences = onOpenLicences) }
    composable<LicencesRoute> { LicencesRoot(onClose = onClose) }
}
