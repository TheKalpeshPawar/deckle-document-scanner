package com.thekalpeshpawar.documentscanner.core.image.storage

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

class ExifOrientationTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())

    @Test
    fun everyOrientationIsReadInBothByteOrders() {
        ExifOrientation.entries.forEach { orientation ->
            listOf(true, false).forEach { isLittleEndian ->
                val bytes = jpeg.withExifOrientation(orientation.tagValue, isLittleEndian)
                assertThat(ExifOrientation.ofJpeg(bytes)).isEqualTo(orientation)
            }
        }
    }

    @Test
    fun unknownValueIsNormal() {
        assertThat(ExifOrientation.ofJpeg(jpeg.withExifOrientation(9))).isEqualTo(ExifOrientation.NORMAL)
    }

    @Test
    fun fileCutAtAnyByteIsNormalOrRead() {
        val bytes = jpeg.withExifOrientation(6)
        bytes.indices.forEach { ExifOrientation.ofJpeg(bytes.copyOf(it)) }
        assertThat(ExifOrientation.ofJpeg(byteArrayOf())).isEqualTo(ExifOrientation.NORMAL)
    }

    @Test
    fun directoryOffsetOutsideTheFileIsNormal() {
        val bytes = jpeg.withExifOrientation(6)
        (16..19).forEach { bytes[it] = 0x7F }
        assertThat(ExifOrientation.ofJpeg(bytes)).isEqualTo(ExifOrientation.NORMAL)
    }
}
