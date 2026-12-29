package com.thekalpeshpawar.documentscanner.feature.crop.di

import com.thekalpeshpawar.documentscanner.feature.crop.CropPages
import com.thekalpeshpawar.documentscanner.feature.crop.CropViewModel
import com.thekalpeshpawar.documentscanner.feature.crop.StoredCropPages
import kotlin.time.Clock
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Provides the crop editor; it needs the data, imaging and processing modules. */
val cropModule: Module = module {
    factory<CropPages> { StoredCropPages(get(), get(), get(), get(), get(), get(), Clock.System) }
    viewModelOf(::CropViewModel)
}
