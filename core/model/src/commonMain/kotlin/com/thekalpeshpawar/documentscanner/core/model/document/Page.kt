package com.thekalpeshpawar.documentscanner.core.model.document

import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotation
import com.thekalpeshpawar.documentscanner.core.model.transform.Keystone
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import kotlin.time.Instant

/**
 * One page of a document: the original image, the crop that de-skews it, the baked warp result,
 * the render-time edits and the recognised text.
 */
data class Page(
    val id: PageId,
    val documentId: DocumentId,
    val index: Int,
    val original: ImageRef,
    val cropQuad: CropQuad,
    val warped: ImageRef?,
    val transform: PageTransform,
    val ocr: OcrState,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /** True when the page came from Drive, so that this device has no original photo of it. */
    val isReceived: Boolean get() = warped == original

    /** True once a crop has been confirmed and the de-skewed image exists. */
    val isCropped: Boolean get() = warped != null

    /** This page with a confirmed crop and its new warped image; recognition starts over. */
    fun withConfirmedCrop(quad: CropQuad, warpedImage: ImageRef, now: Instant): Page =
        copy(cropQuad = quad, warped = warpedImage, ocr = OcrState.Pending, updatedAt = now)

    /** This page with [filter]; recognition starts over when the filter changes. */
    fun withFilter(filter: PageFilter, now: Instant): Page =
        if (filter == transform.filter) this
        else copy(transform = transform.copy(filter = filter), ocr = OcrState.Pending, updatedAt = now)

    /** This page with a new quarter-turn rotation; recognition starts over when it changes. */
    fun withRotation(rotation: Rotation, now: Instant): Page =
        if (rotation == transform.rotation) this else copy(transform = transform.copy(rotation = rotation), ocr = OcrState.Pending, updatedAt = now)

    /** This page turned by 90 degrees as it is seen, [clockwise] or against it. */
    fun turned(clockwise: Boolean, now: Instant): Page {
        val isMirrored = transform.flipHorizontal != transform.flipVertical
        val rotation = transform.rotation
        return withRotation(if (clockwise != isMirrored) rotation.turnedClockwise() else rotation.turnedCounterClockwise(), now)
    }

    /** This page with new mirror settings; recognition starts over when they change. */
    fun withFlip(horizontal: Boolean, vertical: Boolean, now: Instant): Page =
        if (horizontal == transform.flipHorizontal && vertical == transform.flipVertical) this
        else copy(transform = transform.copy(flipHorizontal = horizontal, flipVertical = vertical), ocr = OcrState.Pending, updatedAt = now)

    /** This page with a new fine rotation. */
    fun withFineRotation(rotation: FineRotation, now: Instant): Page =
        if (rotation == transform.fineRotation) this else copy(transform = transform.copy(fineRotation = rotation), updatedAt = now)

    /** This page with a new keystone correction. */
    fun withKeystone(keystone: Keystone, now: Instant): Page =
        if (keystone == transform.keystone) this else copy(transform = transform.copy(keystone = keystone), updatedAt = now)

    /** This page with a new recognition state. */
    fun withOcr(state: OcrState, now: Instant): Page = if (state == ocr) this else copy(ocr = state, updatedAt = now)

    companion object {
        /** A page just captured or imported, with its detected [quad] and no edits. */
        fun captured(
            id: PageId,
            documentId: DocumentId,
            index: Int,
            original: ImageRef,
            quad: CropQuad,
            now: Instant,
        ): Page = Page(
            id = id,
            documentId = documentId,
            index = index,
            original = original,
            cropQuad = quad,
            warped = null,
            transform = PageTransform(),
            ocr = OcrState.Pending,
            createdAt = now,
            updatedAt = now,
        )

        /**
         * A page received from Drive: the finished page [image] is both the original and the cropped image, turned by
         * [rotation], and synced [ocrText] is kept.
         */
        fun received(
            id: PageId,
            documentId: DocumentId,
            index: Int,
            image: ImageRef,
            rotation: Rotation,
            ocrText: String?,
            now: Instant,
        ): Page = Page(
            id = id,
            documentId = documentId,
            index = index,
            original = image,
            cropQuad = CropQuad.FULL,
            warped = image,
            transform = PageTransform(rotation = rotation),
            ocr = OcrState.fromSynced(ocrText),
            createdAt = now,
            updatedAt = now,
        )
    }
}
