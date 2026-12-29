package com.thekalpeshpawar.documentscanner.core.processing

import androidx.test.platform.app.InstrumentationRegistry
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isLessThanOrEqualTo
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.processing.di.processingModule
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class ProcessingModuleDeviceTest {
    @Test
    fun schedulerRunsWithTheLimitsOfThisDevice() = runTest {
        val koin = koinApplication {
            androidContext(InstrumentationRegistry.getInstrumentation().targetContext)
            modules(processingModule, module { single<DispatcherProvider> { DefaultDispatcherProvider() } })
        }.koin
        val result = koin.get<PageScheduler>().run<_, DataError.Local>(WorkKind.WARP, ImageLoad(3000, 4000)) { Result.Success(1) }
        assertThat(result).isEqualTo(Result.Success(1))
        assertThat(koin.get<ProcessingLimits>().fullSizePages).isLessThanOrEqualTo(2)
        assertThat(koin.get<MemoryGauge>().availableBytes()).isGreaterThan(0)
        assertThat(koin.get<SpeedStore>().averages.first().keys).isEqualTo(setOf(WorkKind.WARP))
    }
}
