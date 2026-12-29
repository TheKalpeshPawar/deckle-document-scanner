package com.thekalpeshpawar.documentscanner.feature.settings.di

import com.thekalpeshpawar.documentscanner.feature.settings.LicenceCatalog
import com.thekalpeshpawar.documentscanner.feature.settings.SettingsViewModel
import com.thekalpeshpawar.documentscanner.feature.settings.resources.Res
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Provides the settings; it needs the data module and an `AppVersion`. */
val settingsModule: Module = module {
    factory { LicenceCatalog(Res::readBytes) }
    viewModel { SettingsViewModel(get(), get(), Clock.System, TimeZone::currentSystemDefault, get()) }
}
