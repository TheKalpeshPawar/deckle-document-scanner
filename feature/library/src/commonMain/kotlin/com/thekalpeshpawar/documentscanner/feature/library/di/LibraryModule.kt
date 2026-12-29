package com.thekalpeshpawar.documentscanner.feature.library.di

import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.imaging.render.PagePreviews
import com.thekalpeshpawar.documentscanner.core.ui.toImageBitmap
import com.thekalpeshpawar.documentscanner.feature.library.LibraryViewModel
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Longest edge of a thumbnail in pixels. */
private const val THUMBNAIL_MAX_EDGE = 256

/** Provides the library; it needs the data and imaging modules. */
val libraryModule: Module = module {
    viewModel {
        val previews = get<PagePreviews>()
        LibraryViewModel(get(), get(), get(), get(), Clock.System, TimeZone::currentSystemDefault) { page ->
            previews.load(page, THUMBNAIL_MAX_EDGE).getOrNull()?.toImageBitmap()
        }
    }
}
