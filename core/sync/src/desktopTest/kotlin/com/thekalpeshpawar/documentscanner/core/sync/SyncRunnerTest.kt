package com.thekalpeshpawar.documentscanner.core.sync

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isLessThan
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.drive.DriveAuthClient
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.drive.SignInError
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import com.thekalpeshpawar.documentscanner.core.model.sync.PendingChange
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class SyncRunnerTest {
    private val drive = FakeDrive()
    private val phone = Device(drive, "phone")
    private var next = ConnectedAccount("1", "name@example.com")
    private val auth = object : DriveAuthClient {
        override val account = MutableStateFlow<ConnectedAccount?>(ConnectedAccount("1", "name@example.com"))

        override suspend fun signIn(): Result<ConnectedAccount, SignInError> = Result.Success(next.also { account.value = it })

        override suspend fun signOut(): EmptyResult<SignInError> {
            account.value = null
            return Result.Success(Unit)
        }
    }

    private val gate = object : SyncGate {
        override val isChoosable = true
        override val isOpen = MutableStateFlow(true)
    }

    @AfterTest
    fun close() = phone.close()

    /** Runs [block] beside a runner that tries again after [retryPause]. */
    private fun test(retryPause: kotlin.time.Duration = 5.minutes, block: suspend CoroutineScope.() -> Unit) = runBlocking {
        val runner: Job = launch { SyncRunner(phone.engine, phone.sync, auth, phone.notes, gate, 50.milliseconds, retryPause).run() }
        try {
            block()
        } finally {
            runner.cancel()
        }
    }

    private suspend fun awaitUploaded(vararg names: String) = withTimeout(10.seconds) {
        while (drive.infos.map { it.details.name }.toSet() != names.toSet()) delay(10)
    }

    @Test
    fun changesAreUploadedByThemselves() = test {
        val id = phone.scan("Bill", 50)
        phone.engine.turnOn(id)
        awaitUploaded("Bill")
        phone.documents.rename(id, nameOf("Rent"))
        awaitUploaded("Rent")
        withTimeout(10.seconds) { while ((phone.shown(id).sync as SyncState.Linked).pendingChange != PendingChange.NONE) delay(10) }
        delay(500)
        val calls = drive.operations.size
        delay(500)
        assertThat(drive.operations.size).isEqualTo(calls)
    }

    @Test
    fun deletionReachesDriveByItself() = test {
        val sync = EngineDriveSync(phone.engine, auth, phone.documents, phone.cloud, phone.notes, gate, this)
        val id = phone.scan("Bill", 50)
        sync.setSync(id, isOn = true)
        awaitUploaded("Bill")
        withTimeout(10.seconds) { while (phone.shown(id).sync !is SyncState.Linked) delay(10) }
        assertThat(sync.counts.first()).isEqualTo(SyncCounts(onDrive = 1))
        sync.deleteDocument(id)
        awaitUploaded()
        assertThat(phone.all()).isEmpty()
    }

    @Test
    fun accountIsForgottenWhenAnotherOneSignsIn() = test {
        val sync = EngineDriveSync(phone.engine, auth, phone.documents, phone.cloud, phone.notes, gate, this)
        val id = phone.scan("Bill", 50)
        sync.syncAll()
        awaitUploaded("Bill")
        withTimeout(10.seconds) { while (phone.shown(id).sync !is SyncState.Linked) delay(10) }
        next = ConnectedAccount("1", "renamed@example.com")
        sync.connect()
        assertThat(sync.counts.first().onDrive).isEqualTo(1)
        next = ConnectedAccount("2", "other@example.com")
        sync.connect()
        assertThat(sync.counts.first()).isEqualTo(SyncCounts(unsynced = 1))
        sync.disconnect()
        assertThat(sync.account.first()).isNull()
    }

    @Test
    fun nothingIsSentWithoutAnAccount() = test {
        auth.account.value = null
        phone.engine.turnOn(phone.scan("Bill", 50))
        delay(300)
        assertThat(drive.operations).isEmpty()
        auth.account.value = ConnectedAccount("1", "name@example.com")
        awaitUploaded("Bill")
    }

    @Test
    fun failedUploadIsRepeatedAfterAPauseAndNotAllTheTime() = test(retryPause = 400.milliseconds) {
        var attempts = 0
        drive.before = { attempts++.let { DriveError.NO_CONNECTION } }
        phone.engine.turnOn(phone.scan("Bill", 50))
        delay(700)
        assertThat(attempts).isLessThan(4)
        drive.before = { null }
        awaitUploaded("Bill")
    }

    @Test
    fun newChangeDoesNotWaitForTheRepetition() = test {
        drive.before = { DriveError.NO_CONNECTION }
        phone.engine.turnOn(phone.scan("Bill", 50))
        delay(400)
        drive.before = { null }
        phone.engine.turnOn(phone.scan("Rent", 60))
        awaitUploaded("Bill", "Rent")
    }

    @Test
    fun nothingIsSentWhileTheGateIsClosed() = test {
        gate.isOpen.value = false
        val sync = EngineDriveSync(phone.engine, auth, phone.documents, phone.cloud, phone.notes, gate, this)
        phone.scan("Bill", 50)
        sync.syncAll()
        assertThat(sync.refresh()).isEqualTo(Result.Error(SyncError.WAITS_FOR_WIFI))
        delay(300)
        assertThat(drive.operations).isEmpty()
        gate.isOpen.value = true
        awaitUploaded("Bill")
    }

    @Test
    fun uploadStopsWhenTheGateClosesAndIsMadeUpFor() = test {
        drive.after = { if (it == "create application/pdf") gate.isOpen.value = false }
        phone.engine.turnOn(phone.scan("Bill", 50))
        withTimeout(10.seconds) { gate.isOpen.first { !it } }
        delay(300)
        assertThat(drive.infos).isEmpty()
        assertThat(phone.engine.status.value).isEqualTo(SyncStatus())
        drive.after = {}
        gate.isOpen.value = true
        awaitUploaded("Bill")
    }

    @Test
    fun uploadWithoutChangesDoesNotAskDrive() = test {
        val runner = SyncRunner(phone.engine, phone.sync, auth, phone.notes, gate)
        phone.scan("Bill", 50)
        assertThat(runner.isWaiting.first()).isEqualTo(false)
        assertThat(runner.upload()).isEqualTo(Result.Success(Unit))
        assertThat(drive.operations).isEmpty()
    }
}
