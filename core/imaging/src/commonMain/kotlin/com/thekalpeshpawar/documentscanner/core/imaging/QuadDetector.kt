package com.thekalpeshpawar.documentscanner.core.imaging

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef

/** Suggests the crop of a photographed document. */
interface QuadDetector {
    /**
     * The corners of the document in [image], or [CropQuad.FULL] when none is found.
     * It fails only when the image cannot be read.
     */
    suspend fun detect(image: ImageRef): Result<CropQuad, DataError.Local>
}
