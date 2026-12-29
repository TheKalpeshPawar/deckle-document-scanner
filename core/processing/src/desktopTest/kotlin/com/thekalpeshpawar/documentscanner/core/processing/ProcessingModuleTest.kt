package com.thekalpeshpawar.documentscanner.core.processing

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.processing.di.processingModule
import java.nio.file.Files
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class ProcessingModuleTest {
    @Test
    fun schedulerRunsWithTheLimitsOfThisComputer() = runTest {
        val home = Files.createTempDirectory("documentscanner").toFile()
        val koin = koinApplication {
            modules(
                processingModule,
                module {
                    single { AppDirectories("Linux", home) { null } }
                    single<DispatcherProvider> { DefaultDispatcherProvider() }
                },
            )
        }.koin
        val result = koin.get<PageScheduler>().run<_, DataError.Local>(WorkKind.WARP, ImageLoad(3000, 4000)) { Result.Success(1) }
        assertThat(result).isEqualTo(Result.Success(1))
        assertThat(koin.get<MemoryGauge>().availableBytes()).isGreaterThan(0)
        assertThat(koin.get<SpeedStore>().averages.first().keys).isEqualTo(setOf(WorkKind.WARP))
        assertThat(koin.get<LargeDocumentMonitor>().timePerPage.first()).isNull()
        home.deleteRecursively()
    }
}
