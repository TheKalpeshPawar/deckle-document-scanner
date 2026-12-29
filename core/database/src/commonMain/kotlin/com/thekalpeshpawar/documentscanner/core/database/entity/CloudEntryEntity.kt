package com.thekalpeshpawar.documentscanner.core.database.entity

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/** Row of a document that exists only on Google Drive. */
@Entity(tableName = "cloud_entry")
data class CloudEntryEntity(
    @PrimaryKey val fileId: String,
    val version: Long,
    val name: String,
    val pageCount: Int,
)
