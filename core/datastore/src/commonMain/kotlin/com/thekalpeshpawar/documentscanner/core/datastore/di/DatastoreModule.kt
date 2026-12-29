package com.thekalpeshpawar.documentscanner.core.datastore.di

import com.thekalpeshpawar.documentscanner.core.datastore.AccountDataSource
import com.thekalpeshpawar.documentscanner.core.datastore.SettingsDataSource
import com.thekalpeshpawar.documentscanner.core.datastore.SyncDataSource
import org.koin.core.module.Module
import org.koin.dsl.module

/** Provides the preferences file of the platform. */
internal expect val datastorePlatformModule: Module

/** Provides the stored settings. */
val datastoreModule: Module = module {
    includes(datastorePlatformModule)
    single { SettingsDataSource(get()) }
    single { AccountDataSource(get()) }
    single { SyncDataSource(get()) }
}
