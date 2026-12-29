package com.thekalpeshpawar.documentscanner.core.sync

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.transform.Rotation
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class SyncEngineTest {
    private val drive = FakeDrive()
    private val phone = Device(drive, "phone")
    private val laptop = Device(drive, "laptop")

    @AfterTest
    fun close() {
        phone.close()
        laptop.close()
    }

    private fun test(block: suspend () -> Unit) = runBlocking { block() }

    /** Finishes all drafts and syncs. */
    private suspend fun Device.syncs() {
        all().forEach { documents.finishDraft(it.id) }
        assertThat(engine.sync()).isEqualTo(Result.Success(Unit))
    }

    /** Scans a document on the phone and brings it to the laptop; returns its id on the laptop. */
    private suspend fun shared(vararg pages: Int = intArrayOf(40, 200)): DocumentId {
        phone.engine.turnOn(phone.scan("Bill", *pages))
        phone.syncs()
        laptop.syncs()
        return checkNotNull(laptop.engine.download(laptop.cloud.entries.first().single().fileId).getOrNull())
    }

    private val bill = DocumentId("Bill")

    private suspend fun Device.rename(id: DocumentId, name: String) = documents.rename(id, nameOf(name))

    private suspend fun Device.addPage(id: DocumentId, brightness: Int) {
        documents.appendPages(id, listOf(page(id, brightness)))
        documents.finishDraft(id)
    }

    private fun isClose(actual: List<Int>, vararg expected: Int) = actual.size == expected.size && actual.zip(expected.toList()).all { abs(it.first - it.second) < 4 }

    private suspend fun Device.pending(id: DocumentId) = (shown(id).sync as SyncState.Linked).pendingChange

    @Test
    fun onlyChosenDocumentsAreUploaded() = test {
        phone.scan("Private", 10)
        phone.syncs()
        assertThat(drive.files.keys).isEmpty()
        shared()
        assertThat(drive.infos.map { it.details.name }).containsExactly("Bill")
        assertThat(drive.pdfs.size).isEqualTo(1)
        assertThat(phone.fileCount("exports")).isEqualTo(0)
    }

    @Test
    fun downloadedDocumentLooksTheSameAndIsLinked() = test {
        phone.documents.updatePage(phone.scan("Bill", 40, 200).let { phone.shown(it).stored[1].id }) {
            it.withRotation(Rotation.CLOCKWISE_90, phone.now).copy(ocr = OcrState.Done("total ₹ 42"))
        }
        phone.engine.turnOn(bill)
        phone.syncs()
        laptop.now += 5.days
        laptop.syncs()
        val entry = laptop.cloud.entries.first().single()
        assertThat(entry.name.value to entry.pageCount).isEqualTo("Bill" to 2)
        val copy = laptop.shown(checkNotNull(laptop.engine.download(entry.fileId).getOrNull()))
        assertThat(isClose(copy.pages, 40, 200)).isTrue()
        assertThat(copy.stored.map { it.transform.rotation }).containsExactly(Rotation.NONE, Rotation.CLOCKWISE_90)
        assertThat(copy.stored.map { it.ocr }).containsExactly(OcrState.Pending, OcrState.Done("total ₹ 42"))
        assertThat(copy.stored.all { it.isReceived }).isTrue()
        assertThat(laptop.documents.observeDocument(copy.id).first()?.updatedAt).isEqualTo(phone.documents.observeDocument(bill).first()?.updatedAt)
        assertThat(copy.sync).isEqualTo(phone.shown(bill).sync)
        assertThat(laptop.cloud.entries.first()).isEmpty()
        assertThat(laptop.fileCount("downloads")).isEqualTo(0)
        drive.operations.clear()
        listOf(phone, laptop).forEach { it.syncs() }
        assertThat(drive.operations).containsExactly("list", "list")
    }

    @Test
    fun pagesLoseNothingOnTheirWayBackAndForth() = test {
        val copy = shared()
        val first = laptop.imageBytes(laptop.shown(copy).stored[0])
        repeat(3) { round ->
            laptop.addPage(copy, 100 + round)
            laptop.syncs()
            phone.syncs()
            phone.addPage(bill, 150 + round)
            phone.syncs()
            laptop.syncs()
        }
        assertThat(laptop.shown(copy).pages.size).isEqualTo(8)
        assertThat(laptop.imageBytes(laptop.shown(copy).stored[0]).contentEquals(first)).isTrue()
        assertThat(drive.pdfs.size).isEqualTo(1)
        assertThat(laptop.fileCount("pages")).isEqualTo(8)
    }

    @Test
    fun nameAndTextAreSentWithoutThePdf() = test {
        val copy = shared()
        drive.operations.clear()
        phone.rename(bill, "Bill March")
        phone.documents.updatePage(phone.shown(bill).stored[0].id) { it.copy(ocr = OcrState.Done("text")) }
        phone.syncs()
        assertThat(drive.operations).containsExactly("list", "update")
        laptop.syncs()
        assertThat(laptop.shown(copy).name).isEqualTo("Bill March")
        assertThat(laptop.shown(copy).stored[0].ocr).isEqualTo(OcrState.Done("text"))
    }

    /** Changes the shared "Bill" on both devices; the laptop deletes its first page and finds the conflict. */
    private suspend fun conflict(): Pair<DocumentId, SyncConflict> {
        val copy = shared()
        phone.now += 1.days
        phone.addPage(bill, 90)
        phone.syncs()
        laptop.now += 2.days
        laptop.documents.deletePage(laptop.shown(copy).stored[0].id)
        laptop.syncs()
        return copy to laptop.engine.status.value.conflicts.getValue(copy)
    }

    @Test
    fun changesOnBothSidesWaitForTheUser() = test {
        val (copy, conflict) = conflict()
        assertThat(conflict.onThisDevice).isEqualTo(ConflictVersion("Bill", 1, laptop.now))
        assertThat(conflict.onDrive).isEqualTo(ConflictVersion("Bill", 3, phone.now))
        assertThat(isClose(laptop.shown(copy).pages, 200)).isTrue()
        drive.operations.clear()
        laptop.engine.sync(onlyUploads = true)
        assertThat(laptop.engine.status.value.conflicts.getValue(copy)).isEqualTo(conflict)
        laptop.syncs()
        assertThat(laptop.engine.status.value.conflicts.getValue(copy).foundIn).isEqualTo(conflict.foundIn + 1)
        assertThat(drive.operations).containsExactly("list", "list")
        assertThat(laptop.all().size).isEqualTo(1)
    }

    @Test
    fun renameCountsAsAnEditOnBothSides() = test {
        val copy = shared()
        phone.now += 1.days
        phone.rename(bill, "Rent")
        phone.syncs()
        laptop.now += 2.days
        laptop.rename(copy, "Tax")
        laptop.syncs()
        val conflict = laptop.engine.status.value.conflicts.getValue(copy)
        assertThat(conflict.onThisDevice).isEqualTo(ConflictVersion("Tax", 2, laptop.now))
        assertThat(conflict.onDrive).isEqualTo(ConflictVersion("Rent", 2, phone.now))
        laptop.engine.resolve(conflict, keepsThisDevice = true)
        phone.syncs()
        assertThat(phone.all().map { it.name }).containsExactly("Tax")
    }

    @Test
    fun keptVersionOfThisDeviceReplacesTheOneOnDrive() = test {
        val (copy, conflict) = conflict()
        assertThat(laptop.engine.resolve(conflict, keepsThisDevice = true)).isEqualTo(Result.Success(Unit))
        assertThat(laptop.engine.status.value).isEqualTo(SyncStatus())
        assertThat(laptop.pending(copy)).isEqualTo(PendingChange.NONE)
        phone.syncs()
        assertThat(isClose(phone.shown(bill).pages, 200)).isTrue()
        assertThat(drive.infos.size to drive.pdfs.size).isEqualTo(1 to 1)
        assertThat(phone.all().size to laptop.all().size).isEqualTo(1 to 1)
    }

    @Test
    fun keptVersionOnDriveReplacesTheOneOfThisDevice() = test {
        val (copy, conflict) = conflict()
        drive.before = { DriveError.NO_CONNECTION }
        assertThat(laptop.engine.resolve(conflict, keepsThisDevice = false)).isInstanceOf<Result.Error<*>>()
        assertThat(isClose(laptop.shown(copy).pages, 200)).isTrue()
        assertThat(laptop.engine.status.value.conflicts.keys).isEqualTo(setOf(copy))
        drive.before = { null }
        assertThat(laptop.engine.resolve(conflict, keepsThisDevice = false)).isEqualTo(Result.Success(Unit))
        assertThat(isClose(laptop.shown(copy).pages, 40, 200, 90)).isTrue()
        assertThat(laptop.engine.status.value).isEqualTo(SyncStatus())
        assertThat(laptop.fileCount("pages")).isEqualTo(3)
        laptop.syncs()
        assertThat(laptop.all().size to drive.infos.size).isEqualTo(1 to 1)
    }

    @Test
    fun choiceIsAskedAgainWhenDriveChangedOnceMore() = test {
        val (copy, conflict) = conflict()
        phone.addPage(bill, 120)
        phone.syncs()
        laptop.engine.resolve(conflict, keepsThisDevice = true)
        assertThat(laptop.engine.status.value.conflicts.getValue(copy).onDrive.pageCount).isEqualTo(4)
        phone.syncs()
        assertThat(phone.shown(bill).pages.size).isEqualTo(4)
    }

    @Test
    fun choiceThatCouldNotBeUploadedIsNotForgotten() = test {
        val (_, conflict) = conflict()
        drive.before = { operation -> DriveError.NO_CONNECTION.takeIf { operation != "list" } }
        laptop.engine.resolve(conflict, keepsThisDevice = true)
        drive.before = { null }
        laptop.syncs()
        assertThat(laptop.engine.status.value).isEqualTo(SyncStatus())
        phone.syncs()
        assertThat(isClose(phone.shown(bill).pages, 200)).isTrue()
    }

    @Test
    fun syncAllAsksAboutPausedDocumentsThatWereChangedOnBothSides() = test {
        val copy = shared()
        laptop.engine.turnOff(copy)
        laptop.rename(copy, "Rent")
        phone.addPage(bill, 90)
        phone.syncs()
        laptop.syncs()
        assertThat(laptop.engine.status.value.conflicts.keys).isEmpty()
        laptop.engine.turnOnAll()
        laptop.syncs()
        assertThat(laptop.engine.status.value.conflicts.keys).isEqualTo(setOf(copy))
        laptop.engine.turnOff(copy)
        assertThat(laptop.engine.status.value.conflicts.keys).isEmpty()
    }

    @Test
    fun recognisedTextNeverCausesAConflict() = test {
        val copy = shared()
        phone.addPage(bill, 90)
        phone.syncs()
        laptop.documents.updatePage(laptop.shown(copy).stored[0].id) { it.copy(ocr = OcrState.Done("late")) }
        assertThat(laptop.pending(copy)).isEqualTo(PendingChange.OCR_TEXT)
        laptop.syncs()
        assertThat(laptop.all().map { it.pages.size }).containsExactly(3)
    }

    @Test
    fun documentDeletedOnDriveStaysOnOtherDevices() = test {
        val copy = shared()
        phone.engine.deleteOnDrive(checkNotNull(phone.documents.observeDocument(bill).first()))
        phone.documents.deleteDocument(bill)
        phone.syncs()
        assertThat(drive.files.keys).isEmpty()
        assertThat(phone.cloud.entries.first()).isEmpty()
        laptop.rename(copy, "Changed")
        laptop.syncs()
        assertThat(laptop.shown(copy).sync).isEqualTo(SyncState.LocalOnly)
        assertThat(drive.files.keys).isEmpty()
    }

    @Test
    fun deletionWithoutConnectionIsMadeUpLater() = test {
        shared()
        phone.engine.deleteOnDrive(checkNotNull(phone.documents.observeDocument(bill).first()))
        phone.documents.deleteDocument(bill)
        drive.before = { if (it == "delete") DriveError.NO_CONNECTION else null }
        assertThat(phone.engine.sync()).isEqualTo(Result.Error(SyncError.NO_CONNECTION))
        assertThat(drive.infos.size).isEqualTo(1)
        phone.restart()
        drive.before = { null }
        phone.syncs()
        assertThat(drive.files.keys).isEmpty()
        assertThat(phone.cloud.entries.first()).isEmpty()
    }

    /** Lets the app of [device] end right after [operation] and starts it again. */
    private suspend fun stopAfter(device: Device, operation: String) {
        drive.after = { if (it == operation) throw CancellationException("the app ends") }
        val result = runCatching { device.engine.sync() }
        assertThat(result.exceptionOrNull(), operation).isNotNull()
        drive.after = {}
        device.restart()
    }

    @Test
    fun firstUploadThatWasInterruptedAnywhereEndsWithOneDocument() = test {
        listOf("id", "create application/pdf", "create application/json").forEachIndexed { index, operation ->
            val id = phone.scan("Scan $index", 50)
            phone.engine.turnOn(id)
            stopAfter(phone, operation)
            phone.syncs()
            assertThat(drive.infos.size, operation).isEqualTo(index + 1)
            assertThat(phone.pending(id), operation).isEqualTo(PendingChange.NONE)
            assertThat(phone.fileCount("exports"), operation).isEqualTo(0)
        }
    }

    @Test
    fun updateThatWasInterruptedAnywhereIsNoConflict() = test {
        val copy = shared()
        listOf("create application/pdf", "update", "delete").forEachIndexed { index, operation ->
            phone.addPage(bill, 60 + index)
            stopAfter(phone, operation)
            phone.syncs()
            assertThat(phone.all().map { it.name }, operation).containsExactly("Bill")
            assertThat(phone.pending(bill), operation).isEqualTo(PendingChange.NONE)
            laptop.syncs()
            assertThat(laptop.shown(copy).pages.size, operation).isEqualTo(3 + index)
        }
    }

    @Test
    fun leftoverPdfsAreDeletedOnlyWhenTheyAreOld() = test {
        phone.engine.turnOn(phone.scan("Bill", 50))
        stopAfter(phone, "create application/pdf")
        phone.syncs()
        assertThat(drive.pdfs.size).isEqualTo(2)
        laptop.now += 7.days
        laptop.syncs()
        assertThat(drive.pdfs.size).isEqualTo(2)
        laptop.now += 1.days
        laptop.syncs()
        assertThat(drive.pdfs.size).isEqualTo(1)
        assertThat(laptop.engine.download(drive.infos.single().id)).isInstanceOf<Result.Success<*>>()
    }

    @Test
    fun editsDuringAnUploadAreUploadedNext() = test {
        phone.engine.turnOn(phone.scan("Bill", 50))
        drive.after = { if (it == "create application/pdf") phone.addPage(bill, 120) }
        phone.syncs()
        assertThat(phone.pending(bill)).isEqualTo(PendingChange.CONTENT)
        drive.after = { if (it == "update") phone.rename(bill, "Later") }
        phone.syncs()
        assertThat(phone.pending(bill)).isEqualTo(PendingChange.INFO)
        drive.after = {}
        phone.syncs()
        laptop.syncs()
        val copy = laptop.shown(checkNotNull(laptop.engine.download(drive.infos.single().id).getOrNull()))
        assertThat(copy.name to copy.pages.size).isEqualTo("Later" to 2)
    }

    @Test
    fun changeOfAnotherDeviceDuringAnUploadIsNotOverwritten() = test {
        val copy = shared()
        phone.addPage(bill, 90)
        laptop.rename(copy, "From laptop")
        drive.after = {
            if (it == "create application/pdf") {
                drive.after = {}
                laptop.syncs()
            }
        }
        assertThat(phone.engine.sync()).isEqualTo(Result.Error(SyncError.CHANGED_MEANWHILE))
        assertThat(phone.engine.status.value.failed.keys).isEqualTo(setOf(bill))
        phone.syncs()
        assertThat(phone.all().map { it.name to it.pages.size }).containsExactly("Bill" to 3)
        assertThat(phone.engine.status.value.failed.keys).isEmpty()
        assertThat(phone.engine.status.value.conflicts.keys).isEqualTo(setOf(bill))
    }

    @Test
    fun documentDeletedOrTurnedOffDuringItsUploadStaysThatWay() = test {
        phone.engine.turnOn(phone.scan("Bill", 50))
        drive.after = { if (it == "create application/pdf") phone.documents.deleteDocument(bill) }
        phone.syncs()
        drive.after = {}
        phone.syncs()
        assertThat(drive.infos).isEmpty()
        val other = phone.scan("Other", 60)
        phone.engine.turnOn(other)
        drive.after = { if (it == "create application/pdf") phone.engine.turnOff(other) }
        phone.syncs()
        assertThat(phone.shown(other).sync).isInstanceOf<SyncState.Paused>()
        assertThat(phone.cloud.entries.first()).isEmpty()
    }

    @Test
    fun turningSyncOffPausesItWithoutASecondEntry() = test {
        val copy = shared()
        phone.engine.turnOff(bill)
        phone.addPage(bill, 90)
        phone.syncs()
        assertThat(phone.cloud.entries.first()).isEmpty()
        assertThat(phone.shown(bill).sync).isInstanceOf<SyncState.Paused>()
        laptop.syncs()
        assertThat(laptop.shown(copy).pages.size).isEqualTo(2)
        phone.engine.turnOnAll()
        phone.syncs()
        laptop.syncs()
        assertThat(laptop.shown(copy).pages.size).isEqualTo(3)
        assertThat(drive.infos.size).isEqualTo(1)
    }

    @Test
    fun changesOfOtherDevicesWaitWhileSyncIsOff() = test {
        val copy = shared()
        phone.engine.turnOff(bill)
        laptop.addPage(copy, 90)
        laptop.syncs()
        phone.syncs()
        assertThat(phone.shown(bill).pages.size).isEqualTo(2)
        phone.engine.turnOn(bill)
        phone.syncs()
        assertThat(phone.shown(bill).pages.size).isEqualTo(3)
        phone.engine.turnOff(bill)
        laptop.engine.deleteOnDrive(checkNotNull(laptop.documents.observeDocument(copy).first()))
        laptop.syncs()
        phone.syncs()
        assertThat(phone.shown(bill).sync).isEqualTo(SyncState.LocalOnly)
    }

    @Test
    fun draftIsUploadedOnlyWhenItIsFinished() = test {
        val copy = shared()
        phone.documents.deletePage(phone.shown(bill).stored[0].id)
        drive.operations.clear()
        phone.engine.sync()
        phone.engine.sync(onlyUploads = true)
        assertThat(phone.sync.waitingDocuments.first()).isEmpty()
        assertThat(drive.operations).containsExactly("list", "list")
        assertThat(phone.cloud.entries.first()).isEmpty()
        phone.documents.finishDraft(bill)
        assertThat(phone.sync.waitingDocuments.first()).containsExactly(bill)
        phone.engine.sync()
        laptop.syncs()
        assertThat(isClose(laptop.shown(copy).pages, 200)).isTrue()
    }

    @Test
    fun draftIsNeitherReplacedNorAskedAboutBeforeItIsFinished() = test {
        val copy = shared()
        phone.addPage(bill, 90)
        phone.syncs()
        laptop.documents.deletePage(laptop.shown(copy).stored[0].id)
        laptop.engine.sync()
        assertThat(isClose(laptop.shown(copy).pages, 200)).isTrue()
        assertThat(laptop.engine.status.value).isEqualTo(SyncStatus())
        laptop.syncs()
        val conflict = laptop.engine.status.value.conflicts.getValue(copy)
        laptop.documents.movePage(copy, 0, 0)
        laptop.documents.appendPages(copy, listOf(laptop.page(copy, 10)))
        laptop.engine.resolve(conflict, keepsThisDevice = false)
        assertThat(isClose(laptop.shown(copy).pages, 40, 200, 90)).isTrue()
        assertThat(laptop.documents.observeDocument(copy).first()?.isDraft).isEqualTo(false)
    }

    @Test
    fun discardedDraftChangesNothingOnDrive() = test {
        val copy = shared()
        phone.documents.appendPages(bill, listOf(phone.page(bill, 90)))
        phone.engine.sync()
        phone.documents.discardDraft(bill)
        drive.operations.clear()
        phone.engine.sync()
        assertThat(drive.operations).containsExactly("list")
        assertThat(phone.pending(bill)).isEqualTo(PendingChange.NONE)
        laptop.addPage(copy, 120)
        laptop.syncs()
        phone.engine.sync()
        assertThat(phone.shown(bill).pages.size).isEqualTo(3)
    }

    @Test
    fun editDuringTheUploadOfTheFinishedVersionCanBeDiscarded() = test {
        phone.engine.turnOn(phone.scan("Bill", 50))
        drive.after = { if (it == "create application/pdf") phone.documents.appendPages(bill, listOf(phone.page(bill, 120))) }
        phone.engine.sync()
        drive.after = {}
        assertThat(phone.pending(bill)).isEqualTo(PendingChange.CONTENT)
        phone.documents.discardDraft(bill)
        assertThat(phone.pending(bill)).isEqualTo(PendingChange.NONE)
        assertThat(isClose(phone.shown(bill).pages, 50)).isTrue()
    }

    @Test
    fun finishedChangeThatWasNotUploadedStillWaitsAfterDiscarding() = test {
        val copy = shared()
        phone.addPage(bill, 90)
        phone.documents.appendPages(bill, listOf(phone.page(bill, 120)))
        phone.documents.discardDraft(bill)
        assertThat(phone.pending(bill)).isEqualTo(PendingChange.CONTENT)
        phone.engine.sync()
        laptop.syncs()
        assertThat(isClose(laptop.shown(copy).pages, 40, 200, 90)).isTrue()
    }

    @Test
    fun keptVersionIsStillUploadedWhenLaterEditsAreDiscarded() = test {
        val (copy, conflict) = conflict()
        laptop.documents.appendPages(copy, listOf(laptop.page(copy, 10)))
        laptop.engine.resolve(conflict, keepsThisDevice = true)
        assertThat(laptop.engine.status.value.conflicts.keys).isEmpty()
        laptop.documents.discardDraft(copy)
        laptop.engine.sync()
        phone.syncs()
        assertThat(isClose(phone.shown(bill).pages, 200)).isTrue()
    }

    @Test
    fun syncAllLeavesDraftsOut() = test {
        phone.scan("Bill", 50)
        phone.documents.appendPages(bill, listOf(phone.page(bill, 90)))
        phone.engine.turnOnAll()
        assertThat(phone.shown(bill).sync).isEqualTo(SyncState.LocalOnly)
        phone.documents.finishDraft(bill)
        phone.engine.turnOnAll()
        assertThat(phone.shown(bill).sync).isEqualTo(SyncState.AwaitingFirstUpload)
    }

    @Test
    fun newDraftWithSyncOnWaitsForItsFirstUpload() = test {
        phone.engine.turnOn(phone.scan("Bill", 50))
        phone.documents.appendPages(bill, listOf(phone.page(bill, 90)))
        phone.engine.sync()
        assertThat(drive.infos).isEmpty()
        phone.documents.finishDraft(bill)
        phone.engine.sync()
        assertThat(drive.infos.size).isEqualTo(1)
    }

    @Test
    fun deletedPausedDocumentStaysOnDrive() = test {
        shared()
        phone.engine.turnOff(bill)
        phone.engine.deleteOnDrive(checkNotNull(phone.documents.observeDocument(bill).first()))
        phone.documents.deleteDocument(bill)
        phone.syncs()
        assertThat(phone.cloud.entries.first().map { it.name.value }).containsExactly("Bill")
    }

    @Test
    fun damagedDocumentLeavesNothingBehindAndOthersStillSync() = test {
        val copy = shared()
        phone.addPage(bill, 90)
        phone.engine.turnOn(phone.scan("Other", 10))
        phone.syncs()
        val before = laptop.fileCount("pages")
        val pdf = drive.pdfs.first { it.details.name == "Bill.pdf" }.id
        val whole = drive.contents.getValue(pdf)
        listOf(ByteArray(0), whole.copyOf(whole.size / 2), "%PDF-1.4 of another app\n%%EOF\n".encodeToByteArray()).forEach { damaged ->
            drive.contents[pdf] = damaged
            assertThat(laptop.engine.sync()).isEqualTo(Result.Error(SyncError.DAMAGED))
            assertThat(laptop.shown(copy).pages.size).isEqualTo(2)
            assertThat(laptop.fileCount("pages")).isEqualTo(before)
        }
        assertThat(laptop.cloud.entries.first().map { it.name.value }).containsExactly("Other")
        drive.contents[pdf] = whole
        laptop.syncs()
        assertThat(laptop.shown(copy).pages.size).isEqualTo(3)
    }

    @Test
    fun missingConnectionStopsEverythingAndChangesNothing() = test {
        val copy = shared()
        laptop.rename(copy, "New")
        drive.before = { DriveError.NO_CONNECTION }
        assertThat(laptop.engine.sync()).isEqualTo(Result.Error(SyncError.NO_CONNECTION))
        assertThat(laptop.pending(copy)).isEqualTo(PendingChange.INFO)
        assertThat(laptop.notes.lastSync.first()).isNotNull()
        assertThat(phone.engine.download(DriveFileId("other"))).isEqualTo(Result.Error(SyncError.NO_CONNECTION))
    }

    @Test
    fun secondDownloadReturnsTheSameDocument() = test {
        val copy = shared()
        assertThat(laptop.engine.download(drive.infos.single().id)).isEqualTo(Result.Success(copy))
        assertThat(laptop.all().size).isEqualTo(1)
    }

    @Test
    fun entryThatIsGoneDisappears() = test {
        phone.engine.turnOn(phone.scan("Bill", 50))
        phone.syncs()
        laptop.syncs()
        val entry = laptop.cloud.entries.first().single()
        drive.files.clear()
        assertThat(laptop.engine.download(entry.fileId)).isEqualTo(Result.Error(SyncError.GONE))
        assertThat(laptop.cloud.entries.first()).isEmpty()
    }

    @Test
    fun forgottenAccountKeepsAllDocumentsWithoutLinks() = test {
        val copy = shared()
        laptop.engine.forgetAccount()
        assertThat(laptop.shown(copy).sync).isEqualTo(SyncState.LocalOnly)
        assertThat(laptop.notes.lastSync.first()).isNull()
        assertThat(drive.infos.size).isEqualTo(1)
        assertThat(laptop.notes.installationId()).isNotEqualTo(phone.notes.installationId())
    }

    @Test
    fun onlyUploadsLeaveOtherChangesForTheNextRefresh() = test {
        val copy = shared()
        phone.addPage(bill, 90)
        phone.engine.sync(onlyUploads = true)
        laptop.engine.sync(onlyUploads = true)
        assertThat(laptop.shown(copy).pages.size).isEqualTo(2)
        laptop.syncs()
        assertThat(laptop.shown(copy).pages.size).isEqualTo(3)
    }
}
