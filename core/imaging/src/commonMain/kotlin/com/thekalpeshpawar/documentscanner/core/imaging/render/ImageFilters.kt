package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter

/** Applies page filters. */
fun interface ImageFilters {
    /** A copy of [image] with [filter], or [image] itself when nothing changes; [image] is never modified. */
    fun apply(image: DecodedImage, filter: PageFilter): DecodedImage
}

/** [ImageFilters] with OpenCV; `loadOpenCv` must have run before. */
class OpenCvImageFilters : ImageFilters {
    override fun apply(image: DecodedImage, filter: PageFilter): DecodedImage =
        if (filter == PageFilter.ORIGINAL) image else filterImage(image, filter)
}

/** A copy of [image] with [filter]. */
internal expect fun filterImage(image: DecodedImage, filter: PageFilter): DecodedImage
