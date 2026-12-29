package com.thekalpeshpawar.documentscanner.core.model

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFailure
import assertk.assertions.isFalse
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotation
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotationCrop
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotationError
import com.thekalpeshpawar.documentscanner.core.model.transform.Keystone
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import com.thekalpeshpawar.documentscanner.core.model.transform.TransformStep
import kotlin.test.Test

class TransformsTest {

    @Test
    fun `quarter turns wrap around in both directions`() {
        assertThat(Rotation.CLOCKWISE_270.turnedClockwise()).isEqualTo(Rotation.NONE)
        assertThat(Rotation.NONE.turnedCounterClockwise()).isEqualTo(Rotation.CLOCKWISE_270)
        assertThat(Rotation.fromDegrees(-90)).isEqualTo(Rotation.CLOCKWISE_270)
        assertThat(Rotation.fromDegrees(450)).isEqualTo(Rotation.CLOCKWISE_90)
    }

    @Test
    fun `an angle that is not a quarter turn is a programming error`() {
        assertThat(runCatching { Rotation.fromDegrees(45) }).isFailure()
    }

    @Test
    fun `only odd quarter turns swap the aspect`() {
        assertThat(Rotation.CLOCKWISE_90.swapsAspect).isTrue()
        assertThat(Rotation.CLOCKWISE_270.swapsAspect).isTrue()
        assertThat(Rotation.HALF_TURN.swapsAspect).isFalse()
    }

    @Test
    fun `fine rotation accepts exactly the limits and rejects beyond them`() {
        assertThat(FineRotation.create(15f).successValue().degrees).isEqualTo(15f)
        assertThat(FineRotation.create(-15f).successValue().degrees).isEqualTo(-15f)
        assertThat(FineRotation.create(15.001f).errorValue()).isEqualTo(FineRotationError.OUT_OF_RANGE)
        assertThat(FineRotation.create(-15.001f).errorValue()).isEqualTo(FineRotationError.OUT_OF_RANGE)
    }

    @Test
    fun `fine rotation rejects values that are not numbers`() {
        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { value ->
            assertThat(FineRotation.create(value).errorValue(), name = "$value").isEqualTo(FineRotationError.NOT_FINITE)
        }
    }

    @Test
    fun `negative zero fine rotation is the same as none`() {
        assertThat(FineRotation.create(-0f).successValue()).isEqualTo(FineRotation.NONE)
    }

    @Test
    fun `an unedited page has no render steps`() {
        assertThat(PageTransform().steps()).isEmpty()
    }

    @Test
    fun `render steps follow the fixed order regardless of how the transform was built`() {
        val keystone = Keystone(CropQuad.ordered(listOf(p(0.05f, 0f), p(0.95f, 0f), p(1f, 1f), p(0f, 1f))).successValue())
        val fine = FineRotation.create(3f).successValue()
        val transform = PageTransform(
            filter = PageFilter.SHARPEN,
            flipVertical = true,
            rotation = Rotation.CLOCKWISE_90,
            fineRotation = fine,
            keystone = keystone,
        )
        assertThat(transform.steps()).containsExactly(
            TransformStep.ApplyKeystone(keystone),
            TransformStep.ApplyFineRotation(fine),
            TransformStep.ApplyRotation(Rotation.CLOCKWISE_90),
            TransformStep.ApplyFlip(horizontal = false, vertical = true),
            TransformStep.ApplyFilter(PageFilter.SHARPEN),
        )
    }

    @Test
    fun `crop to fit leaves an unrotated page unchanged`() {
        assertThat(FineRotationCrop.croppedSize(1240, 1754, FineRotation.NONE)).isEqualTo(PixelSize(1240, 1754))
    }

    @Test
    fun `crop to fit of a square at 15 degrees matches the closed form`() {
        assertThat(FineRotationCrop.croppedSize(1000, 1000, FineRotation.create(15f).successValue())).isEqualTo(PixelSize(816, 816))
    }

    @Test
    fun `crop to fit is the same for opposite angles and never exceeds the page`() {
        val plus = FineRotationCrop.croppedSize(1240, 1754, FineRotation.create(7.5f).successValue())
        val minus = FineRotationCrop.croppedSize(1240, 1754, FineRotation.create(-7.5f).successValue())
        assertThat(plus).isEqualTo(minus)
        assertThat(plus.width).isLessThanOrEqualTo(1240)
        assertThat(plus.height).isLessThanOrEqualTo(1754)
    }

    @Test
    fun `crop to fit of an extreme strip stays at least one pixel`() {
        val size = FineRotationCrop.croppedSize(10_000, 1, FineRotation.create(15f).successValue())
        assertThat(size.width >= 1 && size.height == 1).isTrue()
    }
}
