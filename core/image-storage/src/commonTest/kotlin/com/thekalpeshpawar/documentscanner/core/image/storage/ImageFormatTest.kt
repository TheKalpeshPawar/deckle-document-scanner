package com.thekalpeshpawar.documentscanner.core.image.storage

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlin.test.Test

class ImageFormatTest {
    @Test
    fun supportedFormatsAreRecognisedByContent() {
        assertThat(ImageFormat.of(transparentPng)).isEqualTo(ImageFormat.PNG)
        assertThat(ImageFormat.of(cornersWebp)).isEqualTo(ImageFormat.WEBP)
        assertThat(ImageFormat.of(cornersBmp)).isEqualTo(ImageFormat.BMP)
        assertThat(ImageFormat.of("ffd8ffe0".hexToByteArray())).isEqualTo(ImageFormat.JPEG)
    }

    @Test
    fun otherAndCutOffFilesAreNotSupported() {
        val tiff = "49492a00".hexToByteArray()
        val riffAudio = "RIFF1234WAVE".encodeToByteArray()
        val files = listOf(byteArrayOf(), byteArrayOf(0x42), gif, heicStart, tiff, riffAudio, cornersWebp.copyOf(11), transparentPng.copyOf(7))
        files.forEach { assertThat(ImageFormat.of(it), it.toHexString()).isNull() }
    }
}
