package com.thekalpeshpawar.documentscanner.core.datastore.di

import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import com.thekalpeshpawar.documentscanner.core.datastore.createPreferencesStore
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val datastorePlatformModule: Module = module {
    single { createPreferencesStore(get<AppDirectories>()) }
}
