package com.thekalpeshpawar.documentscanner.core.drive.di

import android.app.Application
import com.thekalpeshpawar.documentscanner.core.drive.DriveAuthClient
import com.thekalpeshpawar.documentscanner.core.drive.DriveTokenProvider
import com.thekalpeshpawar.documentscanner.core.drive.auth.AndroidDriveAuth
import com.thekalpeshpawar.documentscanner.core.drive.auth.CurrentActivity
import com.thekalpeshpawar.documentscanner.core.drive.auth.PlayServicesAuthorization
import com.thekalpeshpawar.documentscanner.core.drive.driveHttpClient
import com.thekalpeshpawar.documentscanner.core.drive.httpEngine
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.binds
import org.koin.dsl.module

internal actual val driveAuthModule: Module = module {
    single(createdAtStart = true) { CurrentActivity(androidContext().applicationContext as Application) }
    single {
        AndroidDriveAuth(
            authorization = PlayServicesAuthorization(androidContext(), get(), get()),
            http = driveHttpClient(httpEngine()),
            accounts = get(),
            dispatchers = get(),
        )
    } binds arrayOf(DriveAuthClient::class, DriveTokenProvider::class)
}
