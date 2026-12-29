package com.thekalpeshpawar.documentscanner.core.model

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isSameInstanceAs
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.InvalidOcrTransition
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import kotlin.test.Test

class OcrAndPageTest {

    private val donePage = Page.captured(PageId("p1"), DocumentId("d1"), 0, ImageRef("o.jpg"), CropQuad.FULL, T0)
        .withConfirmedCrop(CropQuad.FULL, ImageRef("w.jpg"), T0)
        .withOcr(OcrState.Done("total 42"), T0)

    @Test
    fun `a turn is the one that is seen, also on a mirrored page`() {
        fun turned(horizontal: Boolean, vertical: Boolean) =
            donePage.withFlip(horizontal, vertical, T0).turned(clockwise = true, T0).transform.rotation
        assertThat(turned(horizontal = false, vertical = false)).isEqualTo(Rotation.CLOCKWISE_90)
        assertThat(turned(horizontal = true, vertical = true)).isEqualTo(Rotation.CLOCKWISE_90)
        assertThat(turned(horizontal = true, vertical = false)).isEqualTo(Rotation.CLOCKWISE_270)
        assertThat(turned(horizontal = false, vertical = true)).isEqualTo(Rotation.CLOCKWISE_270)
        assertThat(donePage.turned(true, T0).turned(false, T0).transform).isEqualTo(donePage.transform)
    }

    @Test
    fun `the recognition lifecycle runs pending to running to done or failed`() {
        assertThat(OcrState.Pending.start().successValue()).isEqualTo(OcrState.Running)
        assertThat(OcrState.Running.complete("x").successValue()).isEqualTo(OcrState.Done("x"))
        assertThat(OcrState.Running.fail().successValue()).isEqualTo(OcrState.Failed)
        assertThat(OcrState.Failed.retry().successValue()).isEqualTo(OcrState.Pending)
        assertThat(OcrState.Running.interrupt().successValue()).isEqualTo(OcrState.Pending)
    }

    @Test
    fun `transitions that skip a state are rejected`() {
        assertThat(OcrState.Running.start().errorValue()).isEqualTo(InvalidOcrTransition(OcrState.Running, "start"))
        assertThat(OcrState.Done("x").start().errorValue()).isEqualTo(InvalidOcrTransition(OcrState.Done("x"), "start"))
        assertThat(OcrState.Pending.complete("x").errorValue()).isEqualTo(InvalidOcrTransition(OcrState.Pending, "complete"))
        assertThat(OcrState.Done("x").retry().errorValue()).isEqualTo(InvalidOcrTransition(OcrState.Done("x"), "retry"))
    }

    @Test
    fun `synced empty text means recognised with no text, while missing text means pending`() {
        assertThat(OcrState.fromSynced("")).isEqualTo(OcrState.Done(""))
        assertThat(OcrState.fromSynced(null)).isEqualTo(OcrState.Pending)
    }

    @Test
    fun `confirming a crop restarts recognition`() {
        val page = donePage.withConfirmedCrop(CropQuad.FULL, ImageRef("w2.jpg"), T1)
        assertThat(page.ocr).isEqualTo(OcrState.Pending)
        assertThat(page.updatedAt).isEqualTo(T1)
    }

    @Test
    fun `changing the filter restarts recognition but setting the same filter changes nothing`() {
        assertThat(donePage.withFilter(PageFilter.ORIGINAL, T1)).isSameInstanceAs(donePage)
        assertThat(donePage.withFilter(PageFilter.BLACK_AND_WHITE, T1).ocr).isEqualTo(OcrState.Pending)
    }

    @Test
    fun `turning or mirroring a page starts recognition over and other values keep the text`() {
        assertThat(donePage.withRotation(Rotation.CLOCKWISE_90, T1).ocr).isEqualTo(OcrState.Pending)
        assertThat(donePage.withFlip(horizontal = true, vertical = false, T1).ocr).isEqualTo(OcrState.Pending)
        assertThat(donePage.withRotation(Rotation.NONE, T1).withFlip(horizontal = false, vertical = false, T1)).isSameInstanceAs(donePage)
    }

    @Test
    fun `a received page starts from its finished image and keeps its turn and synced text`() {
        val page = Page.received(PageId("p2"), DocumentId("d1"), 3, ImageRef("r.jpg"), Rotation.HALF_TURN, "invoice", T0)
        assertThat(page.original).isEqualTo(ImageRef("r.jpg"))
        assertThat(page.cropQuad).isEqualTo(CropQuad.FULL)
        assertThat(page.isReceived).isTrue()
        assertThat(page.isCropped).isTrue()
        assertThat(page.transform.rotation).isEqualTo(Rotation.HALF_TURN)
        assertThat(page.withConfirmedCrop(CropQuad.FULL, ImageRef("w.jpg"), T0).isReceived).isFalse()
        assertThat(donePage.isReceived).isFalse()
        assertThat(page.ocr).isEqualTo(OcrState.Done("invoice"))
    }
}
