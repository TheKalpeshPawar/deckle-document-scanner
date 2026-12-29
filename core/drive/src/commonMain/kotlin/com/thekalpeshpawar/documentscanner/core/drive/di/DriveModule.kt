package com.thekalpeshpawar.documentscanner.core.drive.di

import com.thekalpeshpawar.documentscanner.core.drive.DriveDataSource
import com.thekalpeshpawar.documentscanner.core.drive.KtorDriveDataSource
import com.thekalpeshpawar.documentscanner.core.drive.driveHttpClient
import com.thekalpeshpawar.documentscanner.core.drive.httpEngine
import org.koin.core.module.Module
import org.koin.dsl.module

/** Provides the Google sign-in of this platform. */
internal expect val driveAuthModule: Module

/** Provides the Drive data source and the Google sign-in; it needs `datastoreModule` and a `DispatcherProvider`. */
val driveModule: Module = module {
    includes(driveAuthModule)
    single<DriveDataSource> { KtorDriveDataSource(driveHttpClient(httpEngine()), get(), get()) }
}
