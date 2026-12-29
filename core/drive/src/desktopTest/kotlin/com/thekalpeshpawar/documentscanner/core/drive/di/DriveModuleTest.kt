package com.thekalpeshpawar.documentscanner.core.drive.di

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.datastore.di.datastoreModule
import com.thekalpeshpawar.documentscanner.core.drive.DriveAuthClient
import com.thekalpeshpawar.documentscanner.core.drive.DriveDataSource
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.drive.DriveTokenProvider
import com.thekalpeshpawar.documentscanner.core.drive.FakeTokens
import java.nio.file.Files
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class DriveModuleTest {
    @Test
    fun dataSourceUsesTheTokenProvider() = runTest {
        val home = Files.createTempDirectory("documentscanner").toFile()
        val koin = koinApplication {
            modules(
                datastoreModule,
                driveModule,
                module {
                    single { AppDirectories("Linux", home) { null } }
                    single<DispatcherProvider> { DefaultDispatcherProvider() }
                    single<DriveTokenProvider> { FakeTokens().apply { error = DriveError.SIGN_IN_REQUIRED } }
                },
            )
        }.koin
        assertThat(koin.get<DriveDataSource>().list()).isEqualTo(Result.Error(DriveError.SIGN_IN_REQUIRED))
        assertThat(koin.get<DriveAuthClient>().account.first()).isNull()
    }
}
