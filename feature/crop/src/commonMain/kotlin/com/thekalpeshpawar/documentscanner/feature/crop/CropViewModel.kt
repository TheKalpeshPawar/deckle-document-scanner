package com.thekalpeshpawar.documentscanner.feature.crop

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.common.onFailure
import com.thekalpeshpawar.documentscanner.core.common.onSuccess
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.core.ui.toUiText
import com.thekalpeshpawar.documentscanner.feature.crop.resources.Res
import com.thekalpeshpawar.documentscanner.feature.crop.resources.apply_failed
import com.thekalpeshpawar.documentscanner.feature.crop.resources.no_page_found
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Longest edge in pixels of the photo as it is first shown. */
internal const val PHOTO_EDGE = 2048

/** Longest edge in pixels of the photo once it is enlarged. */
internal const val DETAIL_EDGE = 4096

/** Lets the user place the corners of one page and straighten it. */
class CropViewModel(private val savedState: SavedStateHandle, private val pages: CropPages) : ViewModel() {
    private val pageId = PageId(checkNotNull(savedState.get<String>(PAGE_ID)))

    private val mutableState = MutableStateFlow(CropState(pageNumber = savedState.get<Int>(PAGE_NUMBER) ?: 1))
    val state = mutableState.asStateFlow()

    private val eventChannel = Channel<CropEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    /** The page as it was opened, or null while it is loading. */
    private var page: Page? = null
    private var storedEdits = CropEdits()

    /** The corners when the current drag started. */
    private var quadBeforeDrag = CropQuad.FULL
    private var detection: Job? = null
    private var detail: Job? = null

    init {
        viewModelScope.launch {
            pages.page(pageId).onSuccess { open(it) }.onFailure { showPhotoError(it) }
        }
    }

    fun onAction(action: CropAction) {
        when (action) {
            CropAction.OnCloseClick -> close()
            CropAction.OnKeepEditingClick -> mutableState.update { it.copy(isConfirmingDiscard = false) }
            CropAction.OnDiscardClick -> eventChannel.trySend(CropEvent.Closed)
            CropAction.OnMessageGone -> mutableState.update { it.copy(message = null) }
            else -> if (state.value.isEditable) edit(action)
        }
    }

    private fun edit(action: CropAction) {
        when (action) {
            is CropAction.OnDragStart -> startDrag(action.handle)
            is CropAction.OnDrag -> state.value.draggedHandle?.let { move(quadBeforeDrag, it, action.dx, action.dy) }
            CropAction.OnDragEnd -> mutableState.update { it.copy(draggedHandle = null) }
            is CropAction.OnNudge -> {
                stopDetection()
                move(state.value.edits.quad, action.handle, action.dx, action.dy)
            }
            CropAction.OnAutoDetectClick -> detect()
            CropAction.OnWholeImageClick -> {
                stopDetection()
                changeQuad(CropQuad.FULL)
            }
            CropAction.OnStraightenClick -> showStraightening(!state.value.isStraightening)
            CropAction.OnEditCornersClick -> showStraightening(false)
            is CropAction.OnStraighteningChange -> changeStraightening(action.straightening)
            CropAction.OnResetStraighteningClick -> changeStraightening(Straightening())
            CropAction.OnPhotoEnlarged -> loadDetail()
            CropAction.OnApplyClick -> apply()
            else -> Unit
        }
    }

    private suspend fun open(opened: Page) {
        page = opened
        storedEdits = CropEdits(opened.cropQuad, Straightening.of(opened.transform))
        pages.photoSize(opened)
            .onSuccess { size ->
                pages.photo(opened, PHOTO_EDGE)
                    .onSuccess { photo ->
                        mutableState.update {
                            it.copy(
                                photo = photo,
                                photoSize = size,
                                storedTransform = opened.transform,
                                edits = savedState.get<FloatArray>(EDITS)?.toEdits() ?: storedEdits,
                            )
                        }
                    }
                    .onFailure { showPhotoError(it) }
            }
            .onFailure { showPhotoError(it) }
    }

    private fun showPhotoError(error: DataError.Local) = mutableState.update { it.copy(photoError = error.toUiText()) }

    private fun startDrag(handle: CropHandleId) {
        stopDetection()
        quadBeforeDrag = state.value.edits.quad
        mutableState.update { it.copy(draggedHandle = handle, isMoveRefused = false) }
    }

    private fun move(start: CropQuad, handle: CropHandleId, dx: Float, dy: Float) {
        val moved = start.moved(handle, dx, dy)
        if (moved == null) mutableState.update { it.copy(isMoveRefused = true) } else changeQuad(moved, showsCorners = false)
    }

    private fun changeQuad(quad: CropQuad, showsCorners: Boolean = true) {
        changeEdits(state.value.edits.copy(quad = quad))
        mutableState.update { it.copy(isMoveRefused = false, isStraightening = it.isStraightening && !showsCorners) }
    }

    private fun changeStraightening(straightening: Straightening) {
        changeEdits(state.value.edits.copy(straightening = straightening))
        showStraightening(true)
    }

    private fun changeEdits(edits: CropEdits) {
        savedState[EDITS] = edits.toFloats()
        mutableState.update { it.copy(edits = edits) }
    }

    private fun showStraightening(isShown: Boolean) =
        mutableState.update { it.copy(isStraightening = isShown, draggedHandle = null, isMoveRefused = false) }

    private fun detect() {
        val page = page ?: return
        if (state.value.isDetecting) return
        mutableState.update { it.copy(isDetecting = true, message = null) }
        detection = viewModelScope.launch {
            val found = pages.detect(page).getOrNull()?.takeIf { it != CropQuad.FULL }
            mutableState.update { it.copy(isDetecting = false) }
            if (found != null) {
                changeQuad(found)
            } else {
                mutableState.update { it.copy(message = UiText.Resource(Res.string.no_page_found)) }
            }
        }
    }

    private fun stopDetection() {
        detection?.cancel()
        mutableState.update { it.copy(isDetecting = false) }
    }

    private fun loadDetail() {
        val page = page ?: return
        val size = state.value.photoSize
        if (detail != null || maxOf(size.width, size.height) <= PHOTO_EDGE) return
        detail = viewModelScope.launch {
            pages.photo(page, DETAIL_EDGE).onSuccess { photo -> mutableState.update { it.copy(photo = photo) } }
        }
    }

    private fun apply() {
        val page = page ?: return
        stopDetection()
        val edits = state.value.edits
        if (page.isCropped && edits == storedEdits) {
            eventChannel.trySend(CropEvent.Closed)
            return
        }
        mutableState.update { it.copy(isApplying = true, message = null) }
        viewModelScope.launch {
            pages.save(page, edits.quad, edits.straightening.applyTo(page.transform))
                .onSuccess { eventChannel.send(CropEvent.Closed) }
                .onFailure { error -> mutableState.update { it.copy(isApplying = false, message = error.toApplyMessage()) } }
        }
    }

    private fun close() {
        val current = state.value
        when {
            current.isApplying -> Unit
            current.photo != null && current.edits != storedEdits -> mutableState.update { it.copy(isConfirmingDiscard = true) }
            else -> eventChannel.trySend(CropEvent.Closed)
        }
    }

    private companion object {
        /** Names of the arguments of [CropRoute]. */
        const val PAGE_ID = "pageId"
        const val PAGE_NUMBER = "pageNumber"

        /** Key of the unsaved changes. */
        const val EDITS = "edits"
    }
}

private fun DataError.Local.toApplyMessage(): UiText =
    if (this == DataError.Local.DISK_FULL) toUiText() else UiText.Resource(Res.string.apply_failed)

/** The corner coordinates, the angle and the two tilts. */
private fun CropEdits.toFloats(): FloatArray = floatArrayOf(
    *quad.corners.flatMap { listOf(it.x, it.y) }.toFloatArray(),
    straightening.degrees,
    straightening.verticalTilt.toFloat(),
    straightening.horizontalTilt.toFloat(),
)

private fun FloatArray.toEdits(): CropEdits? {
    if (size != 11) return null
    val quad = CropQuad.ordered(List(4) { NormalizedPoint(this[it * 2], this[it * 2 + 1]) }).getOrNull() ?: return null
    return CropEdits(quad, Straightening(this[8], this[9].toInt(), this[10].toInt()))
}
