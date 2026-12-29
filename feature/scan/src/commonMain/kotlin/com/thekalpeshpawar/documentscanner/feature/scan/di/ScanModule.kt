package com.thekalpeshpawar.documentscanner.feature.scan.di

import com.thekalpeshpawar.documentscanner.feature.scan.PageImporter
import com.thekalpeshpawar.documentscanner.feature.scan.PageThumbnails
import com.thekalpeshpawar.documentscanner.feature.scan.ScanViewModel
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Provides the Scan screen; it needs the data, imaging and processing modules. */
val scanModule: Module = module {
    factory { PageImporter(get(), get(), get(), get(), get(), Clock.System, TimeZone::currentSystemDefault) }
    factoryOf(::PageThumbnails)
    viewModelOf(::ScanViewModel)
}
