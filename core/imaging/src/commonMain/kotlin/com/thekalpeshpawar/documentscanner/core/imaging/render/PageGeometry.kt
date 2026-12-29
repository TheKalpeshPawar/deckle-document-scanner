package com.thekalpeshpawar.documentscanner.core.imaging.render

import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform

/** Where the points of a photo lie on the finished page, by the same rules as [PageRenderer]. */
class PageGeometry private constructor(
    /** Size of the page in full resolution. */
    val size: PixelSize,
    private val toPage: Homography,
) {
    private val toPhoto = toPage.inverse()

    /** The 3 by 3 matrix, row by row, that maps fractions of the photo to pixels of the page. */
    val matrix: DoubleArray get() = toPage.values.copyOf()

    /** The pixel of the page that shows the point at [x] and [y], given as fractions of the photo. */
    fun toPage(x: Double, y: Double): Pair<Double, Double> = toPage.map(x, y)

    /** The point of the photo, as fractions of its size, that the pixel of the page at [x] and [y] shows. */
    fun toPhoto(x: Double, y: Double): Pair<Double, Double> = toPhoto.map(x, y)

    companion object {
        /** The geometry of a photo of [photo] size, cropped to [quad] and changed by the geometric edits of [transform]. */
        fun of(photo: PixelSize, quad: CropQuad, transform: PageTransform): PageGeometry =
            pageLayout(photo, quad, transform).let { PageGeometry(it.size, it.toPage) }
    }
}
