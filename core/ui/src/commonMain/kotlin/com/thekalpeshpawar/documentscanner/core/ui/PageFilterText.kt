package com.thekalpeshpawar.documentscanner.core.ui

import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.ui.resources.Res
import com.thekalpeshpawar.documentscanner.core.ui.resources.filter_auto_enhance
import com.thekalpeshpawar.documentscanner.core.ui.resources.filter_black_and_white
import com.thekalpeshpawar.documentscanner.core.ui.resources.filter_grayscale
import com.thekalpeshpawar.documentscanner.core.ui.resources.filter_original
import com.thekalpeshpawar.documentscanner.core.ui.resources.filter_sharpen
import org.jetbrains.compose.resources.StringResource

/** Short name of this filter. */
val PageFilter.label: StringResource
    get() = when (this) {
        PageFilter.ORIGINAL -> Res.string.filter_original
        PageFilter.GRAYSCALE -> Res.string.filter_grayscale
        PageFilter.BLACK_AND_WHITE -> Res.string.filter_black_and_white
        PageFilter.AUTO_ENHANCE -> Res.string.filter_auto_enhance
        PageFilter.SHARPEN -> Res.string.filter_sharpen
    }
