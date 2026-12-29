package com.thekalpeshpawar.documentscanner.core.imaging.di

import com.thekalpeshpawar.documentscanner.core.image.storage.di.imageStorageModule
import com.thekalpeshpawar.documentscanner.core.imaging.OpenCvQuadDetector
import com.thekalpeshpawar.documentscanner.core.imaging.QuadDetector
import com.thekalpeshpawar.documentscanner.core.imaging.render.ImageFilters
import com.thekalpeshpawar.documentscanner.core.imaging.render.OpenCvImageFilters
import com.thekalpeshpawar.documentscanner.core.imaging.render.OpenCvPageRenderer
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageCropper
import com.thekalpeshpawar.documentscanner.core.imaging.render.PagePreviews
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageRenderer
import com.thekalpeshpawar.documentscanner.core.imaging.render.memoryLimit
import com.thekalpeshpawar.documentscanner.core.imaging.render.previewCacheBytes
import org.koin.core.module.Module
import org.koin.dsl.module

/** Provides image processing; it needs a `DispatcherProvider`, a `PageScheduler`, and `AppDirectories` on Desktop. */
val imagingModule: Module = module {
    includes(imageStorageModule)
    single<QuadDetector> { OpenCvQuadDetector(get(), get()) }
    single<ImageFilters> { OpenCvImageFilters() }
    single<PageRenderer> { OpenCvPageRenderer(get(), get(), get()) }
    single { PageCropper(get(), get(), get()) }
    single { PagePreviews(get(), get(), get(), previewCacheBytes(memoryLimit())) }
}
