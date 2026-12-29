package com.thekalpeshpawar.documentscanner.core.sync

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.common.onFailure
import com.thekalpeshpawar.documentscanner.core.data.CloudEntryRepository
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.StoredDocument
import com.thekalpeshpawar.documentscanner.core.data.SyncRepository
import com.thekalpeshpawar.documentscanner.core.datastore.SyncDataSource
import com.thekalpeshpawar.documentscanner.core.drive.BytesUploadContent
import com.thekalpeshpawar.documentscanner.core.drive.DriveDataSource
import com.thekalpeshpawar.documentscanner.core.drive.DriveFile
import com.thekalpeshpawar.documentscanner.core.drive.FileUploadContent
import com.thekalpeshpawar.documentscanner.core.export.DocumentExporter
import com.thekalpeshpawar.documentscanner.core.export.ExportProgress
import com.thekalpeshpawar.documentscanner.core.export.ExportedFile
import com.thekalpeshpawar.documentscanner.core.export.PdfReader
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.RemoteObservation
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncAction
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncRules
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path

private const val JSON = "application/json"
private const val PDF = "application/pdf"
private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000

/** One of the two versions in a conflict. */
data class ConflictVersion(
    val name: String,
    val pageCount: Int,
    /** Time of its last edit, or null when it is unknown. */
    val editedAt: Instant?,
)

/** A document that was changed on this device and on another one; nothing is synced until the user keeps one version. */
data class SyncConflict(
    val id: DocumentId,
    val onThisDevice: ConflictVersion,
    val onDrive: ConflictVersion,
    /** The version on Drive that the user decides about. */
    val driveVersion: DriveVersion,
    /** Number of the complete sync that found it; a later one asks again. */
    val foundIn: Int,
)

/** What the sync does now, and what went wrong at the last attempt. */
data class SyncStatus(
    val isSyncing: Boolean = false,
    val uploading: Set<DocumentId> = emptySet(),
    val downloading: Set<DriveFileId> = emptySet(),
    /** Documents whose last upload or update failed. */
    val failed: Map<DocumentId, SyncError> = emptyMap(),
    /** Documents that wait for a decision of the user. */
    val conflicts: Map<DocumentId, SyncConflict> = emptyMap(),
)

/** Keeps the documents whose sync is on equal to their copies on the Drive of the connected account. */
class SyncEngine(
    private val drive: DriveDataSource,
    private val documents: DocumentRepository,
    private val sync: SyncRepository,
    private val cloud: CloudEntryRepository,
    private val notes: SyncDataSource,
    private val exporter: DocumentExporter,
    private val images: PageImageStore,
    private val dispatchers: DispatcherProvider,
    private val clock: Clock,
    /** Folder for files that are being downloaded. */
    private val folder: Path,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) {
    private val logger = appLogger("Sync")

    /** Number of complete syncs since the start of the app. */
    private var syncCount = 0

    /** Held while files on Drive are read and changed. */
    private val mutex = Mutex()

    private val currentStatus = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = currentStatus.asStateFlow()

    /**
     * Uploads all local changes. Unless [onlyUploads] is true, it also applies the changes of other devices and
     * fetches the list of documents that are only on Drive. The first problem is returned; other documents still sync.
     */
    suspend fun sync(onlyUploads: Boolean = false): EmptyResult<SyncError> = mutex.withLock {
        if (!onlyUploads) syncCount++
        currentStatus.update { it.copy(isSyncing = true) }
        try {
            syncDocuments(onlyUploads)
        } finally {
            currentStatus.update { it.copy(isSyncing = false) }
        }
    }

    /** Turns the document on Drive with the id [file] into a document on this device. */
    suspend fun download(file: DriveFileId): Result<DocumentId, SyncError> = mutex.withLock {
        val existing = sync.documents().getOrNull().orEmpty().firstOrNull { it.sync.driveFile == file }
        if (existing != null) return@withLock Result.Success(existing.id)
        currentStatus.update { it.copy(downloading = it.downloading + file) }
        try {
            val remote = when (val library = library()) {
                is Result.Error -> return@withLock library
                is Result.Success -> library.data.documents[file]
            }
            if (remote == null) {
                cloud.remove(file)
                return@withLock Result.Error(SyncError.GONE)
            }
            val id = DocumentId.random()
            fetch(remote, id).useOrDelete { fetched ->
                documents.createDocument(fetched.document, fetched.pages)
            }.also { if (it is Result.Success) cloud.remove(file) }.let { result ->
                when (result) {
                    is Result.Error -> result
                    is Result.Success -> Result.Success(id)
                }
            }
        } finally {
            currentStatus.update { it.copy(downloading = it.downloading - file) }
        }
    }

    /** Turns sync on for the document [id]; the next [sync] uploads it. */
    suspend fun turnOn(id: DocumentId) {
        documents.updateSync(id) { it.turnedOn() }
    }

    /** Turns sync off for the document [id]. Its copy on Drive stays and is used again when sync is turned on. */
    suspend fun turnOff(id: DocumentId) {
        documents.updateSync(id) { it.turnedOff() }
        forget(id)
    }

    /**
     * Ends [conflict]: the version of this device replaces the one on Drive when [keepsThisDevice] is true, and the
     * version on Drive replaces the one of this device otherwise. When Drive has yet another version, the user is asked again.
     */
    suspend fun resolve(conflict: SyncConflict, keepsThisDevice: Boolean): EmptyResult<SyncError> = mutex.withLock {
        val library = when (val result = library()) {
            is Result.Error -> return@withLock result
            is Result.Success -> result.data
        }
        val state = sync.stored(conflict.id).getOrNull()?.document?.sync as? SyncState.Linked
        val remote = state?.let { library.documents[it.fileId] }
        if (state == null || remote == null) forget(conflict.id)
        val isKnown = remote?.version == conflict.driveVersion
        val error = when {
            state == null -> null
            remote == null || !isKnown -> syncDocument(conflict.id, library)
            keepsThisDevice -> {
                documents.updateSync(conflict.id) { SyncState.Linked(state.fileId, remote.version, PendingChange.CONTENT) }
                syncDocument(conflict.id, library)
            }
            else -> applyRemote(conflict.id, remote).also { if (it == null) forget(conflict.id) }
        }
        error?.let { Result.Error(it) } ?: Result.Success(Unit)
    }

    /** Forgets the problems of the document [id]. */
    fun forget(id: DocumentId) = currentStatus.update { it.copy(failed = it.failed - id, conflicts = it.conflicts - id) }

    /** Turns sync on for every finished document whose sync is off. */
    suspend fun turnOnAll() {
        sync.documents().getOrNull().orEmpty().filter { SyncRules.isSyncAllCandidate(it.sync) && !it.isDraft }.forEach { turnOn(it.id) }
    }

    /**
     * Notes that the copy of the deleted document [document] has to be deleted on Drive too. It is called before the
     * document is deleted on this device; the next [sync] deletes the copy.
     */
    suspend fun deleteOnDrive(document: Document) {
        val file = (document.sync as? SyncState.Linked)?.fileId ?: notes.reservedFile(document.id) ?: return
        notes.addDeletion(file)
        notes.reserveFile(document.id, null)
    }

    /** Turns sync off everywhere and forgets everything about the account, for example when it is disconnected. */
    suspend fun forgetAccount() = mutex.withLock {
        sync.unlinkAll()
        cloud.replaceAll(emptyList())
        notes.clear()
        currentStatus.value = SyncStatus()
    }

    private suspend fun syncDocuments(onlyUploads: Boolean): EmptyResult<SyncError> {
        val library = when (val result = library()) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }
        var problem = deleteWaiting(library)
        val local = when (val result = sync.documents()) {
            is Result.Error -> return Result.Error(result.error.toSyncError())
            is Result.Success -> result.data
        }
        for (document in local.filter { it.sync != SyncState.LocalOnly && (!onlyUploads || it.sync.waits && !it.isDraft) }) {
            val error = syncDocument(document.id, library)
            currentStatus.update { it.copy(failed = if (error == null) it.failed - document.id else it.failed + (document.id to error)) }
            problem = problem ?: error
            if (error?.stopsSync == true) break
        }
        if (problem?.stopsSync == true) return Result.Error(problem)
        if (!onlyUploads) {
            library.leftovers.forEach { drive.delete(it) }
            notes.setLastSync(clock.now())
        }
        updateCloudEntries(library)
        return problem?.let { Result.Error(it) } ?: Result.Success(Unit)
    }

    private val SyncState.waits: Boolean
        get() = this == SyncState.AwaitingFirstUpload || this is SyncState.Linked && pendingChange != PendingChange.NONE

    private suspend fun library(): Result<RemoteLibrary, SyncError> = when (val files = drive.list()) {
        is Result.Error -> Result.Error(files.error.toSyncError())
        is Result.Success -> Result.Success(RemoteLibrary(files.data, today()))
    }

    private fun today(): Long = clock.now().toEpochMilliseconds() / MILLIS_PER_DAY

    /** Lists the documents of [library] that have no copy on this device. */
    private suspend fun updateCloudEntries(library: RemoteLibrary) {
        val local = sync.documents().getOrNull().orEmpty()
        val linked = local.mapNotNull { it.sync.driveFile ?: notes.reservedFile(it.id) }.toSet()
        val hidden = linked + notes.waitingDeletions.first() + deleted
        cloud.replaceAll(library.documents.values.filter { it.id !in hidden }.map { it.toCloudEntry() })
    }

    /** Documents that this sync deleted on Drive, although its file list still contains them. */
    private var deleted = emptySet<DriveFileId>()

    private suspend fun deleteWaiting(library: RemoteLibrary): SyncError? {
        deleted = emptySet()
        for (id in notes.waitingDeletions.first()) {
            val files = listOfNotNull(id, library.documents[id]?.pdf)
            files.forEach { file -> drive.delete(file).onFailure { return it.toSyncError() } }
            deleted = deleted + id
            notes.removeDeletion(id)
        }
        return null
    }

    /** Brings one document in line with Drive; returns the problem, or null. */
    private suspend fun syncDocument(id: DocumentId, library: RemoteLibrary): SyncError? {
        val stored = sync.stored(id).getOrNull() ?: return null
        val state = stored.document.sync
        val remote = state.driveFile?.let { library.documents[it] }
        val observation = when {
            remote == null -> RemoteObservation.Missing
            state is SyncState.Linked && remote.isUnnotedUploadOf(notes.installationId(), state.syncedVersion) ->
                RemoteObservation.Present(state.syncedVersion)
            else -> RemoteObservation.Present(remote.version)
        }
        val decided = SyncRules.decide(state, observation)
        val action = if (stored.document.isDraft) SyncRules.forDraft(decided) else decided
        if (action != SyncAction.AskUser) currentStatus.update { it.copy(conflicts = it.conflicts - id) }
        return when (action) {
            SyncAction.None -> null
            SyncAction.UploadNew -> showing(id) { uploadNew(stored) }
            is SyncAction.Upload -> showing(id) { upload(stored, checkNotNull(remote), action.includesPdf) }
            SyncAction.ApplyRemote -> applyRemote(id, checkNotNull(remote))
            SyncAction.AskUser -> askUser(stored, checkNotNull(remote)).let { null }
            SyncAction.BecomeLocalOnly -> documents.updateSync(id) { SyncState.LocalOnly }.let { null }
        }
    }

    private suspend fun showing(id: DocumentId, upload: suspend () -> SyncError?): SyncError? {
        currentStatus.update { it.copy(uploading = it.uploading + id) }
        return try {
            upload()
        } finally {
            currentStatus.update { it.copy(uploading = it.uploading - id) }
        }
    }

    /** Uploads a document for the first time, into the file that an interrupted attempt has reserved. */
    private suspend fun uploadNew(stored: StoredDocument): SyncError? {
        val id = stored.document.id
        val file = notes.reservedFile(id) ?: when (val result = drive.newFileId()) {
            is Result.Error -> return result.error.toSyncError()
            is Result.Success -> result.data.also { notes.reserveFile(id, it) }
        }
        val pdf = when (val result = uploadPdf(stored)) {
            is Result.Error -> return result.error
            is Result.Success -> result.data
        }
        val details = RemoteLibrary.infoDetails(stored.document, stored.pages.size, pdf, notes.installationId(), base = null)
        return when (val created = drive.create(file, details, stored.toInfoContent())) {
            is Result.Error -> created.error.toSyncError()
            is Result.Success -> {
                noteUpload(stored, created.data)
                notes.reserveFile(id, null)
                null
            }
        }
    }

    /** Replaces the version [remote] on Drive by [stored]. */
    private suspend fun upload(stored: StoredDocument, remote: RemoteDocument, includesPdf: Boolean): SyncError? {
        val synced = (stored.document.sync as SyncState.Linked).syncedVersion
        var pdf = remote.pdf
        if (includesPdf) {
            pdf = when (val result = uploadPdf(stored)) {
                is Result.Error -> return result.error
                is Result.Success -> result.data
            }
            val current = library()
            val version = current.getOrNull()?.documents?.get(remote.id)?.version
            if (version != remote.version) {
                drive.delete(pdf)
                return if (current is Result.Error) current.error else SyncError.CHANGED_MEANWHILE
            }
        }
        val details = RemoteLibrary.infoDetails(stored.document, stored.pages.size, pdf, notes.installationId(), base = synced)
        return when (val updated = drive.update(remote.id, details, stored.toInfoContent())) {
            is Result.Error -> updated.error.toSyncError()
            is Result.Success -> {
                noteUpload(stored, updated.data)
                if (pdf != remote.pdf) drive.delete(remote.pdf)
                null
            }
        }
    }

    /** Notes the finished upload; when the document was deleted in the meantime, its copy on Drive is deleted too. */
    private suspend fun noteUpload(stored: StoredDocument, file: DriveFile) = withContext(NonCancellable) {
        sync.markUploaded(stored, file.id, file.version).onFailure { notes.addDeletion(file.id) }
    }

    /** Uploads the finished pages of [stored] as a new PDF file. */
    private suspend fun uploadPdf(stored: StoredDocument): Result<DriveFileId, SyncError> {
        var exported = emptyList<ExportedFile>()
        try {
            when (val export = exporter.export(stored.document.name, stored.pages, ExportFormat.PDF).last()) {
                is ExportProgress.Failed -> return Result.Error(export.error.toSyncError())
                is ExportProgress.Finished -> exported = export.files
                is ExportProgress.Running -> error("the export ended without a result")
            }
            val file = exported.single()
            val id = when (val result = drive.newFileId()) {
                is Result.Error -> return Result.Error(result.error.toSyncError())
                is Result.Success -> result.data
            }
            return when (val created = drive.create(id, RemoteLibrary.pdfDetails(file.name, today()), FileUploadContent(file.path, PDF, fileSystem))) {
                is Result.Error -> Result.Error(created.error.toSyncError())
                is Result.Success -> Result.Success(id)
            }
        } finally {
            withContext(NonCancellable) { exporter.discard(exported) }
        }
    }

    private fun StoredDocument.toInfoContent() = BytesUploadContent(
        InfoFile(
            createdAt = document.createdAt.toEpochMilliseconds(),
            modifiedAt = document.updatedAt.toEpochMilliseconds(),
            pages = pages.map { InfoPage((it.ocr as? OcrState.Done)?.text) },
        ).toBytes(),
        JSON,
    )

    /** Replaces the document [id] by the version [remote]. */
    private suspend fun applyRemote(id: DocumentId, remote: RemoteDocument): SyncError? =
        (fetch(remote, id).useOrDelete { sync.replace(id, it) } as? Result.Error)?.error

    /** Notes that the user has to choose between [stored] and [remote]. */
    private fun askUser(stored: StoredDocument, remote: RemoteDocument) {
        val document = stored.document
        val conflict = SyncConflict(
            id = document.id,
            onThisDevice = ConflictVersion(document.name.value, stored.pages.size, document.updatedAt),
            onDrive = ConflictVersion(remote.name.value, remote.pageCount, remote.modifiedAt),
            driveVersion = remote.version,
            foundIn = syncCount,
        )
        currentStatus.update { it.copy(conflicts = it.conflicts + (document.id to conflict)) }
    }

    /** Downloads [remote] as the content of the document [id]. */
    private suspend fun fetch(remote: RemoteDocument, id: DocumentId): Result<StoredDocument, SyncError> {
        val info = when (val bytes = drive.read(remote.id)) {
            is Result.Error -> return Result.Error(bytes.error.toSyncError())
            is Result.Success -> InfoFile.of(bytes.data) ?: return Result.Error(SyncError.DAMAGED)
        }
        val file = folder / "${Uuid.random()}.pdf"
        val pages = mutableListOf<Page>()
        var isComplete = false
        try {
            withContext(dispatchers.io) { fileSystem.createDirectories(folder) }
            drive.download(remote.pdf, file).onFailure { return Result.Error(it.toSyncError()) }
            var saveError: SyncError? = null
            val count = withContext(dispatchers.io) {
                PdfReader.readPages(file, fileSystem) { page ->
                    val pageId = PageId.random()
                    val text = info.pages.getOrNull(pages.size)?.text
                    when (val image = images.saveOriginal(pageId, Buffer().write(page.image))) {
                        is Result.Error -> saveError = image.error.toSyncError()
                        is Result.Success -> pages += Page.received(pageId, id, pages.size, image.data, page.rotation, text, clock.now())
                    }
                    saveError == null
                }
            }
            saveError?.let { return Result.Error(it) }
            if (count != info.pages.size) return Result.Error(SyncError.DAMAGED)
            isComplete = true
            val document = Document(
                id = id,
                name = remote.name,
                createdAt = Instant.fromEpochMilliseconds(info.createdAt),
                updatedAt = Instant.fromEpochMilliseconds(info.modifiedAt),
                sync = SyncState.downloaded(remote.id, remote.version),
            )
            return Result.Success(StoredDocument(document, pages))
        } catch (exception: IOException) {
            logger.w(exception) { "A document from Drive could not be stored" }
            return Result.Error(SyncError.DEVICE_STORAGE)
        } finally {
            withContext(NonCancellable + dispatchers.io) {
                fileSystem.delete(file)
                if (!isComplete) images.delete(pages.map { it.original })
            }
        }
    }

    /** Saves the fetched document with [save]; its images are deleted when that fails. */
    private suspend fun Result<StoredDocument, SyncError>.useOrDelete(
        save: suspend (StoredDocument) -> EmptyResult<DataError.Local>,
    ): EmptyResult<SyncError> = withContext(NonCancellable) {
        when (val fetched = this@useOrDelete) {
            is Result.Error -> fetched
            is Result.Success -> when (val saved = save(fetched.data)) {
                is Result.Success -> saved
                is Result.Error -> {
                    images.delete(fetched.data.pages.map { it.original })
                    Result.Error(saved.error.toSyncError())
                }
            }
        }
    }
}
