package com.thekalpeshpawar.documentscanner.core.processing

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ProcessingLimitsTest {
    @Test
    fun oneCoreStaysFreeExceptOnASingleCore() {
        assertThat(limitsFor(cores = 1)).isEqualTo(ProcessingLimits(1, 1))
        assertThat(limitsFor(cores = 2, maxFullSizePages = 2)).isEqualTo(ProcessingLimits(1, 1))
        assertThat(limitsFor(cores = 8, maxFullSizePages = 2)).isEqualTo(ProcessingLimits(7, 2))
        assertThat(limitsFor(cores = 16)).isEqualTo(ProcessingLimits(15, 15))
    }

    @Test
    fun memoryOfLargePhotosDoesNotOverflow() {
        assertThat(ImageLoad(16_000, 12_500, copies = 4).bytes).isEqualTo(3_200_000_000L)
    }

    @Test
    fun detectionCopyIsNotAFullSizePage() {
        assertThat(ImageLoad(1024, 1024).isFullSize).isFalse()
        assertThat(ImageLoad(3000, 4000).isFullSize).isTrue()
        assertThat(ImageLoad(50_000, 50_000).isFullSize).isTrue()
    }

    @Test
    fun emptyImageIsRefused() {
        listOf(Triple(0, 10, 1), Triple(10, -1, 1), Triple(10, 10, 0)).forEach { (width, height, copies) ->
            assertFailsWith<IllegalArgumentException>("$width x $height, $copies") { ImageLoad(width, height, copies) }
        }
    }
}
