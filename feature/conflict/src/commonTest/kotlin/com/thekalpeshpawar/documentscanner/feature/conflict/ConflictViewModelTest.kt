package com.thekalpeshpawar.documentscanner.feature.conflict

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.sync.ConflictVersion
import com.thekalpeshpawar.documentscanner.core.sync.SyncConflict
import com.thekalpeshpawar.documentscanner.core.sync.SyncError
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class ConflictViewModelTest {
    private val sync = FakeDriveSync()

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun viewModel() = ConflictViewModel(sync) { TimeZone.of("Asia/Kolkata") }

    private fun conflict(name: String, version: Long = 7, foundIn: Int = 1) = SyncConflict(
        id = DocumentId(name),
        onThisDevice = ConflictVersion(name, 3, Instant.parse("2026-12-27T20:00:00Z")),
        onDrive = ConflictVersion("$name on Drive", 2, null),
        driveVersion = DriveVersion(version),
        foundIn = foundIn,
    )

    @Test
    fun `both versions are described and none is chosen`() {
        sync.conflicts.value = listOf(conflict("Bill"))
        assertThat(viewModel().state.value).isEqualTo(ConflictUi(VersionUi("Bill", 3, "2026-12-28 01:30"), VersionUi("Bill on Drive", 2, null)))
    }

    @Test
    fun `nothing is deleted without a choice`() {
        sync.conflicts.value = listOf(conflict("Bill"))
        viewModel().onConfirm()
        assertThat(sync.calls).isEmpty()
    }

    @Test
    fun `conflicts are asked one after the other and a choice is not carried over`() {
        sync.conflicts.value = listOf(conflict("Bill"), conflict("Rent"))
        val viewModel = viewModel()
        viewModel.onChoose(keepsThisDevice = true)
        viewModel.onConfirm()
        assertThat(viewModel.state.value?.onThisDevice?.name).isEqualTo("Rent")
        assertThat(viewModel.state.value?.keepsThisDevice).isNull()
        viewModel.onConfirm()
        viewModel.onChoose(keepsThisDevice = false)
        viewModel.onConfirm()
        assertThat(viewModel.state.value).isNull()
        assertThat(sync.calls).containsExactly("resolve Bill true", "resolve Rent false")
    }

    @Test
    fun `a newer version on Drive needs a new choice`() {
        sync.conflicts.value = listOf(conflict("Bill"))
        val viewModel = viewModel()
        viewModel.onChoose(keepsThisDevice = true)
        sync.conflicts.value = listOf(conflict("Bill", version = 8))
        assertThat(viewModel.state.value?.keepsThisDevice).isNull()
        viewModel.onConfirm()
        assertThat(sync.calls).isEmpty()
    }

    @Test
    fun `failure is shown and can be repeated`() {
        sync.conflicts.value = listOf(conflict("Bill"))
        sync.resolveResult = Result.Error(SyncError.NO_CONNECTION)
        val viewModel = viewModel()
        viewModel.onChoose(keepsThisDevice = false)
        viewModel.onConfirm()
        assertThat(viewModel.state.value?.error).isNotNull()
        sync.resolveResult = Result.Success(Unit)
        viewModel.onConfirm()
        assertThat(viewModel.state.value).isNull()
    }

    @Test
    fun `postponed question comes back with the next complete sync`() {
        sync.conflicts.value = listOf(conflict("Bill"))
        val viewModel = viewModel()
        viewModel.onLater()
        assertThat(viewModel.state.value).isNull()
        sync.conflicts.value = listOf(conflict("Bill", foundIn = 2))
        assertThat(viewModel.state.value).isNotNull()
        assertThat(sync.calls).isEmpty()
    }
}
