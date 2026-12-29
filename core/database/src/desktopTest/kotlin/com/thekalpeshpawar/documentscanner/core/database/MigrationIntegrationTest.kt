package com.thekalpeshpawar.documentscanner.core.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.database.entity.DraftKind
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class MigrationIntegrationTest {
    private val folder = Files.createTempDirectory("migration").toFile()

    @AfterTest
    fun deleteFolder() {
        folder.deleteRecursively()
    }

    /** The statements that create the database as it was in [version]. */
    private fun statements(version: Int): List<String> {
        val file = File("schemas/${DocumentScannerDatabase::class.qualifiedName}/$version.json")
        val schema = Json.parseToJsonElement(file.readText()).jsonObject.getValue("database").jsonObject
        fun JsonObject.sql(key: String) = getValue(key).jsonPrimitive.content
        val tables = schema.getValue("entities").jsonArray.map { it.jsonObject }.flatMap { table ->
            val indices = table["indices"]?.jsonArray.orEmpty().map { it.jsonObject.sql("createSql") }
            val triggers = table["contentSyncTriggers"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }
            (listOf(table.sql("createSql")) + indices + triggers).map { it.replace("\${TABLE_NAME}", table.sql("tableName")) }
        }
        val views = schema["views"]?.jsonArray.orEmpty().map { it.jsonObject }
            .map { it.sql("createSql").replace("\${VIEW_NAME}", it.sql("viewName")) }
        return tables + views + schema.getValue("setupQueries").jsonArray.map { it.jsonPrimitive.content }
    }

    @Test
    fun documentsOfTheFirstVersionAreFinishedAndStillFound() = runBlocking {
        val path = File(folder, "documents.db").path
        val old = BundledSQLiteDriver().open(path)
        statements(1).forEach { old.execSQL(it) }
        old.execSQL("INSERT INTO document (id, name, createdAt, updatedAt, syncMode) VALUES ('bill', 'Electricity', 1, 2, 'LOCAL_ONLY')")
        old.execSQL("PRAGMA user_version = 1")
        old.close()

        val database = Room.databaseBuilder<DocumentScannerDatabase>(path).open()
        val document = checkNotNull(database.documentDao().document("bill"))
        assertThat(document.name to document.draft).isEqualTo("Electricity" to DraftKind.NONE)
        database.documentDao().updateDocument(document.copy(draft = DraftKind.NEW, name = "Water"))
        assertThat(database.documentDao().observeDocument("bill").first()?.draft).isEqualTo(DraftKind.NEW)
        assertThat(database.documentDao().documents().map { it.name }).containsExactly("Water")
        database.close()
    }
}
