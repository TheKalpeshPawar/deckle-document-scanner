package com.thekalpeshpawar.documentscanner.core.sync

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.data.RoomCloudEntryRepository
import com.thekalpeshpawar.documentscanner.core.data.RoomDocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.RoomSyncRepository
import com.thekalpeshpawar.documentscanner.core.database.DocumentScannerDatabase
import com.thekalpeshpawar.documentscanner.core.database.open
import com.thekalpeshpawar.documentscanner.core.datastore.SyncDataSource
import com.thekalpeshpawar.documentscanner.core.export.FileDocumentExporter
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.image.storage.FilePageImageStore
import com.thekalpeshpawar.documentscanner.core.image.storage.toPageJpeg
import com.thekalpeshpawar.documentscanner.core.imaging.render.OpenCvPageRenderer
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import java.awt.Color
import java.awt.image.BufferedImage
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import okio.Buffer
import okio.FileSystem
import okio.Path

fun nameOf(text: String): DocumentName = checkNotNull(DocumentName.create(text).getOrNull())

private object NoLimits : PageScheduler {
    override val isWaitingForMemory = MutableStateFlow(false)

    override suspend fun <T, E : Error> run(kind: WorkKind, load: ImageLoad, work: suspend () -> Result<T, E>) = work()
}

/** A device with its own database, images and notes that uses [drive]. */
class Device(private val drive: FakeDrive, name: String) {
    private val folder: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "$name-${Uuid.random()}"
    private val dispatchers = DefaultDispatcherProvider()
    private val database = Room.inMemoryDatabaseBuilder<DocumentScannerDatabase>().open()
    private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val images = FilePageImageStore(folder, dispatchers)

    var now: Instant = Instant.fromEpochSeconds(1_800_000_000)
    private val clock = object : Clock {
        override fun now(): Instant = this@Device.now
    }

    val documents = RoomDocumentRepository(database.documentDao(), images, clock, dispatchers)
    val sync = RoomSyncRepository(database.documentDao(), images)
    val cloud = RoomCloudEntryRepository(database.cloudEntryDao())
    val notes = SyncDataSource(PreferenceDataStoreFactory.createWithPath(scope = storeScope) { folder / "notes.preferences_pb" })
    var engine = newEngine()
        private set

    private fun newEngine(): SyncEngine {
        val renderer = OpenCvPageRenderer(images, { image, _ -> image }, dispatchers)
        val exporter = FileDocumentExporter(renderer, images, NoLimits, dispatchers, clock, folder / "exports")
        return SyncEngine(drive, documents, sync, cloud, notes, exporter, images, dispatchers, clock, folder / "downloads")
    }

    /** Forgets everything that is only in memory, like a new start of the app. */
    fun restart() {
        engine = newEngine()
    }

    fun close() {
        storeScope.cancel()
        database.close()
        FileSystem.SYSTEM.deleteRecursively(folder)
    }

    /** Adds a document with one page for each of [brightness], drawn in this gray tone. */
    suspend fun scan(name: String, vararg brightness: Int): DocumentId {
        val id = DocumentId(name)
        documents.createDocument(Document(id, nameOf(name), now, now, SyncState.LocalOnly), brightness.map { page(id, it) })
        return id
    }

    suspend fun page(document: DocumentId, brightness: Int): Page {
        val image = BufferedImage(60, 90, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            color = Color(brightness, brightness, brightness)
            fillRect(0, 0, 60, 90)
            dispose()
        }
        val id = PageId.random()
        val original = checkNotNull(images.saveOriginal(id, Buffer().write(DecodedImage(image).toPageJpeg(95).bytes)).getOrNull())
        return Page.captured(id, document, 0, original, CropQuad.FULL, now)
    }

    suspend fun all(): List<StoredShown> = documents.observeDocuments(DocumentSortOrder.NAME_ASC).first().map { shown(it.document.id) }

    suspend fun shown(id: DocumentId): StoredShown {
        val stored = checkNotNull(sync.stored(id).getOrNull())
        return StoredShown(id, stored.document.name.value, stored.pages.map { brightnessOf(it) }, stored.document.sync, stored.pages)
    }

    private suspend fun brightnessOf(page: Page): Int =
        checkNotNull(images.load(page.warped ?: page.original).getOrNull()).image.getRGB(30, 45) and 0xFF

    suspend fun imageBytes(page: Page): ByteArray = FileSystem.SYSTEM.read(folder / page.original.path) { readByteArray() }

    /** Number of files in the folders of images, exports and downloads. */
    fun fileCount(name: String): Int =
        FileSystem.SYSTEM.listOrNull(folder / name)?.sumOf { FileSystem.SYSTEM.listRecursively(it).count { file -> !FileSystem.SYSTEM.metadata(file).isDirectory } + if (FileSystem.SYSTEM.metadata(it).isDirectory) 0 else 1 } ?: 0
}

/** A document as the user sees it; [pages] are the gray tones of its pages. */
data class StoredShown(val id: DocumentId, val name: String, val pages: List<Int>, val sync: SyncState, val stored: List<Page>)
