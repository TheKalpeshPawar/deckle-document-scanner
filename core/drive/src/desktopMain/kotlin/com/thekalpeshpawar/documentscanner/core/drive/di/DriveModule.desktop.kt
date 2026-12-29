package com.thekalpeshpawar.documentscanner.core.drive.di

import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import com.thekalpeshpawar.documentscanner.core.drive.DriveAuthClient
import com.thekalpeshpawar.documentscanner.core.drive.DriveTokenProvider
import com.thekalpeshpawar.documentscanner.core.drive.auth.DesktopDriveAuth
import com.thekalpeshpawar.documentscanner.core.drive.auth.GoogleClient
import com.thekalpeshpawar.documentscanner.core.drive.auth.RefreshTokenStorage
import com.thekalpeshpawar.documentscanner.core.drive.driveHttpClient
import com.thekalpeshpawar.documentscanner.core.drive.httpEngine
import org.koin.core.module.Module
import org.koin.dsl.binds
import org.koin.dsl.module

internal actual val driveAuthModule: Module = module {
    single {
        DesktopDriveAuth(
            client = GoogleClient.ofThisBuild(),
            http = driveHttpClient(httpEngine()),
            storage = RefreshTokenStorage(get<AppDirectories>().data.toPath().resolve("google-sign-in")),
            accounts = get(),
            dispatchers = get(),
        )
    } binds arrayOf(DriveAuthClient::class, DriveTokenProvider::class)
}
