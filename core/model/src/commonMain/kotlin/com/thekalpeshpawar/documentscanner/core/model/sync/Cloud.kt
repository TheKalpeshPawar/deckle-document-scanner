package com.thekalpeshpawar.documentscanner.core.model.sync

import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName

/** A document that exists on Drive but not on this device; downloading turns it into a document. */
data class CloudEntry(
    val fileId: DriveFileId,
    val version: DriveVersion,
    val name: DocumentName,
    val pageCount: Int,
) {
    /** Badges of a cloud entry: only the cloud badge. */
    val badges: Set<Badge> get() = setOf(Badge.CLOUD)
}

/** The Google account connected on this device, for example `"1083…"` and `"name@gmail.com"`. */
data class ConnectedAccount(val accountId: String, val email: String)
