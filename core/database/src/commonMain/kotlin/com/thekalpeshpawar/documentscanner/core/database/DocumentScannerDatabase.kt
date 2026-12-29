package com.thekalpeshpawar.documentscanner.core.database

import androidx.room3.AutoMigration
import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.thekalpeshpawar.documentscanner.core.database.dao.CloudEntryDao
import com.thekalpeshpawar.documentscanner.core.database.dao.DocumentDao
import com.thekalpeshpawar.documentscanner.core.database.dao.SearchDao
import com.thekalpeshpawar.documentscanner.core.database.entity.CloudEntryEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.DocumentEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.DocumentFtsEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.FirstPageView
import com.thekalpeshpawar.documentscanner.core.database.entity.PageEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.PageFtsEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.SavedPageEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.SavedVersionEntity

internal const val DATABASE_FILE_NAME = "documents.db"

/** The app's local database. */
@Database(
    entities = [
        DocumentEntity::class,
        DocumentFtsEntity::class,
        PageEntity::class,
        PageFtsEntity::class,
        SavedVersionEntity::class,
        SavedPageEntity::class,
        CloudEntryEntity::class,
    ],
    views = [FirstPageView::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@ConstructedBy(DocumentScannerDatabaseConstructor::class)
abstract class DocumentScannerDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao

    abstract fun searchDao(): SearchDao

    abstract fun cloudEntryDao(): CloudEntryDao
}

/** Creates the generated implementation of [DocumentScannerDatabase]. */
@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object DocumentScannerDatabaseConstructor : RoomDatabaseConstructor<DocumentScannerDatabase> {
    override fun initialize(): DocumentScannerDatabase
}

/** Opens the database with the SQLite version bundled in the app. */
fun RoomDatabase.Builder<DocumentScannerDatabase>.open(): DocumentScannerDatabase =
    setDriver(BundledSQLiteDriver()).build()
