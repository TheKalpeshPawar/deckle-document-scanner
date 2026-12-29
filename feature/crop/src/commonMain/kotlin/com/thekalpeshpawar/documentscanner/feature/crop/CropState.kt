package com.thekalpeshpawar.documentscanner.feature.crop

import androidx.compose.ui.graphics.ImageBitmap
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageGeometry
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.ui.UiText

/** The changes that the user can make in the crop editor. */
data class CropEdits(val quad: CropQuad = CropQuad.FULL, val straightening: Straightening = Straightening())

/** Content of the crop editor. */
data class CropState(
    /** Position of the page in its document, starting at 1. */
    val pageNumber: Int = 1,
    /** The original photo without edits, or null while it is loading. */
    val photo: ImageBitmap? = null,
    /** Full size of the original photo in pixels. */
    val photoSize: PixelSize = PixelSize(1, 1),
    /** The stored edits of the page, of which the rotation and the flips are shown here. */
    val storedTransform: PageTransform = PageTransform(),
    val edits: CropEdits = CropEdits(),
    /** The handle that is being dragged, or null. */
    val draggedHandle: CropHandleId? = null,
    /** True after the last move was refused because the corners would not form a page. */
    val isMoveRefused: Boolean = false,
    /** True while the finished page and its sliders are shown instead of the photo and its corners. */
    val isStraightening: Boolean = false,
    val isDetecting: Boolean = false,
    val isApplying: Boolean = false,
    /** True while the user is asked whether to discard the changes. */
    val isConfirmingDiscard: Boolean = false,
    /** Why the photo cannot be shown, or null. */
    val photoError: UiText? = null,
    /** Message to show now, or null. */
    val message: UiText? = null,
) {
    /** Where the points of the whole photo are shown while the corners are placed. */
    val photoGeometry: PageGeometry by lazy {
        val turned = PageTransform(
            rotation = storedTransform.rotation,
            flipHorizontal = storedTransform.flipHorizontal,
            flipVertical = storedTransform.flipVertical,
        )
        PageGeometry.of(photoSize, CropQuad.FULL, turned)
    }

    /** Where the points of the photo lie on the finished page. */
    val pageGeometry: PageGeometry by lazy {
        PageGeometry.of(photoSize, edits.quad, edits.straightening.applyTo(storedTransform))
    }

    /** True when the page can be changed. */
    val isEditable: Boolean get() = photo != null && !isApplying
}

/** What the user does in the crop editor. */
sealed interface CropAction {
    data class OnDragStart(val handle: CropHandleId) : CropAction

    /** The dragged handle is [dx] and [dy] away from where it started, as fractions of the photo size. */
    data class OnDrag(val dx: Float, val dy: Float) : CropAction

    data object OnDragEnd : CropAction

    /** Moves [handle] by [dx] and [dy], as fractions of the photo size. */
    data class OnNudge(val handle: CropHandleId, val dx: Float, val dy: Float) : CropAction

    data object OnAutoDetectClick : CropAction

    data object OnWholeImageClick : CropAction

    /** Opens or closes the sliders. */
    data object OnStraightenClick : CropAction

    /** Returns to the photo and its corners. */
    data object OnEditCornersClick : CropAction

    data class OnStraighteningChange(val straightening: Straightening) : CropAction

    data object OnResetStraighteningClick : CropAction

    /** The photo is enlarged so much that a sharper copy is needed. */
    data object OnPhotoEnlarged : CropAction

    data object OnApplyClick : CropAction

    data object OnCloseClick : CropAction

    data object OnKeepEditingClick : CropAction

    data object OnDiscardClick : CropAction

    /** The message has disappeared by itself. */
    data object OnMessageGone : CropAction
}

/** Navigation that follows once the changes are saved or discarded. */
sealed interface CropEvent {
    data object Closed : CropEvent
}
