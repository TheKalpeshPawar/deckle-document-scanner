package com.thekalpeshpawar.documentscanner.core.database.di

import androidx.room3.RoomDatabase
import com.thekalpeshpawar.documentscanner.core.database.DocumentScannerDatabase
import com.thekalpeshpawar.documentscanner.core.database.open
import org.koin.core.module.Module
import org.koin.dsl.module

/** Provides the database builder of the platform. */
internal expect val databasePlatformModule: Module

/** Provides the database and its DAOs. */
val databaseModule: Module = module {
    includes(databasePlatformModule)
    single { get<RoomDatabase.Builder<DocumentScannerDatabase>>().open() }
    single { get<DocumentScannerDatabase>().documentDao() }
    single { get<DocumentScannerDatabase>().searchDao() }
    single { get<DocumentScannerDatabase>().cloudEntryDao() }
}
