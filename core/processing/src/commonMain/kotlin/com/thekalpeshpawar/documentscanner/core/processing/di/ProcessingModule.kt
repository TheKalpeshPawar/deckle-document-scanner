package com.thekalpeshpawar.documentscanner.core.processing.di

import com.thekalpeshpawar.documentscanner.core.datastore.SettingsDataSource
import com.thekalpeshpawar.documentscanner.core.datastore.di.datastoreModule
import com.thekalpeshpawar.documentscanner.core.processing.DataStoreSpeedStore
import com.thekalpeshpawar.documentscanner.core.processing.LargeDocumentMonitor
import com.thekalpeshpawar.documentscanner.core.processing.LimitedPageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.SpeedStore
import org.koin.core.module.Module
import org.koin.dsl.module

/** Provides the limits and the memory gauge of the platform. */
internal expect val processingPlatformModule: Module

/** Provides page scheduling; it needs a `DispatcherProvider`, and `AppDirectories` on Desktop. */
val processingModule: Module = module {
    includes(processingPlatformModule, datastoreModule)
    single<SpeedStore> { DataStoreSpeedStore(get()) }
    single<PageScheduler> { LimitedPageScheduler(get(), get(), get(), get()) }
    single { LargeDocumentMonitor(get(), get(), get<SettingsDataSource>().appPreferences) }
}
