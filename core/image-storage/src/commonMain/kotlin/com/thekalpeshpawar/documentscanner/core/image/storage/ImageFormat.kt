package com.thekalpeshpawar.documentscanner.core.image.storage

/** Image formats that can become a page. */
enum class ImageFormat(
    /** Extension of the stored file, for example `jpg`. */
    val extension: String,
    /** Endings of file names in this format, in lower case and without a dot. */
    val suffixes: List<String>,
    /** Media types of this format, for example `image/jpeg`. */
    val mimeTypes: List<String>,
) {
    JPEG("jpg", listOf("jpg", "jpeg"), listOf("image/jpeg")),
    PNG("png", listOf("png"), listOf("image/png")),
    WEBP("webp", listOf("webp"), listOf("image/webp")),
    BMP("bmp", listOf("bmp"), listOf("image/bmp", "image/x-ms-bmp")),
    ;

    companion object {
        /** The format of the file content [bytes], or null when it is not supported. */
        fun of(bytes: ByteArray): ImageFormat? = when {
            bytes.hasAt(0, 0xFF, 0xD8, 0xFF) -> JPEG
            bytes.hasAt(0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> PNG
            bytes.hasAt(0, 0x52, 0x49, 0x46, 0x46) && bytes.hasAt(8, 0x57, 0x45, 0x42, 0x50) -> WEBP
            bytes.hasAt(0, 0x42, 0x4D) -> BMP
            else -> null
        }

        private fun ByteArray.hasAt(offset: Int, vararg values: Int): Boolean =
            size >= offset + values.size && values.indices.all { this[offset + it] == values[it].toByte() }
    }
}
