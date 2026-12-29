package com.thekalpeshpawar.documentscanner.core.database.di

import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import com.thekalpeshpawar.documentscanner.core.database.databaseBuilder
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val databasePlatformModule: Module = module {
    single { databaseBuilder(get<AppDirectories>()) }
}
