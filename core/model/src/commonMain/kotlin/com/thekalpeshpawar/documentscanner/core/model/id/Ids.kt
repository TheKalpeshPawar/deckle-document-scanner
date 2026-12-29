package com.thekalpeshpawar.documentscanner.core.model.id

import kotlin.jvm.JvmInline
import kotlin.uuid.Uuid

/** Identifier of a document, a random UUID string. */
@JvmInline
value class DocumentId(val value: String) {
    companion object {
        /** Creates a new random identifier. */
        fun random(): DocumentId = DocumentId(Uuid.random().toString())
    }
}

/** Identifier of a page, a random UUID string. */
@JvmInline
value class PageId(val value: String) {
    companion object {
        /** Creates a new random identifier. */
        fun random(): PageId = PageId(Uuid.random().toString())
    }
}

/** Identifier Google Drive assigns to a file, for example `1a2B3c`. */
@JvmInline
value class DriveFileId(val value: String)

/** Random number the app writes to a Drive file with every change, so that other devices notice the change. */
@JvmInline
value class DriveVersion(val value: Long)

/** Location of an image file in app-private storage, for example `pages/3f2c/original.jpg`. */
@JvmInline
value class ImageRef(val path: String)
