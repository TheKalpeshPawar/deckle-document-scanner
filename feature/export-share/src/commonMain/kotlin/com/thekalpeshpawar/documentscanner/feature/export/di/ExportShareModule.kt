package com.thekalpeshpawar.documentscanner.feature.export.di

import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.imaging.render.PagePreviews
import com.thekalpeshpawar.documentscanner.core.ui.toImageBitmap
import com.thekalpeshpawar.documentscanner.feature.export.ExportRunner
import com.thekalpeshpawar.documentscanner.feature.export.ExportViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Longest edge of a thumbnail in pixels. */
private const val THUMBNAIL_MAX_EDGE = 256

/** Provides the Export screen; it needs the data, export and imaging modules. */
val exportShareModule: Module = module {
    single { ExportRunner(get(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    viewModel {
        val previews = get<PagePreviews>()
        ExportViewModel(get(), get(), get(), get(), get()) { page -> previews.load(page, THUMBNAIL_MAX_EDGE).getOrNull()?.toImageBitmap() }
    }
}
