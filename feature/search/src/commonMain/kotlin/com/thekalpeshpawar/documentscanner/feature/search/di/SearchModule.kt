package com.thekalpeshpawar.documentscanner.feature.search.di

import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.imaging.render.PagePreviews
import com.thekalpeshpawar.documentscanner.core.ui.toImageBitmap
import com.thekalpeshpawar.documentscanner.feature.search.SearchViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Longest edge of a thumbnail in pixels. */
private const val THUMBNAIL_MAX_EDGE = 256

/** Provides the search; it needs the data and imaging modules. */
val searchModule: Module = module {
    viewModel {
        val previews = get<PagePreviews>()
        SearchViewModel(get(), get(), get(), get()) { page -> previews.load(page, THUMBNAIL_MAX_EDGE).getOrNull()?.toImageBitmap() }
    }
}
